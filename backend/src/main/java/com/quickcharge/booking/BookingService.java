package com.quickcharge.booking;

import com.quickcharge.audit.AuditService;
import com.quickcharge.common.ApiException;
import com.quickcharge.common.QrCodeService;
import com.quickcharge.pricing.PricingService;
import com.quickcharge.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final PricingService pricingService;
    private final QrCodeService qrCodeService;
    private final AuditService auditService;

    public BookingService(NamedParameterJdbcTemplate jdbc,
                          PricingService pricingService,
                          QrCodeService qrCodeService,
                          AuditService auditService) {
        this.jdbc = jdbc;
        this.pricingService = pricingService;
        this.qrCodeService = qrCodeService;
        this.auditService = auditService;
    }

    public record CreateBookingRequest(
            @NotNull UUID stationId,
            @NotNull UUID portId,
            UUID vehicleId,
            @NotNull Instant startTime,
            @NotNull Instant endTime,
            String idempotencyKey
    ) {}

    public record CancelBookingRequest(String reason) {}

    public record RescheduleRequest(@NotNull Instant startTime, @NotNull Instant endTime) {}

    public record CheckInRequest(String qrCodeToken) {}

    @Transactional
    public Map<String, Object> createBooking(CreateBookingRequest req, String headerIdempotencyKey) {
        UUID userId = SecurityUtils.requireUserId();
        String idemKey = (headerIdempotencyKey != null && !headerIdempotencyKey.isBlank())
                ? headerIdempotencyKey.trim()
                : (req.idempotencyKey() != null && !req.idempotencyKey().isBlank() ? req.idempotencyKey().trim() : null);

        if (idemKey != null) {
            List<UUID> existing = jdbc.queryForList(
                    "SELECT id FROM bookings WHERE idempotency_key = :k",
                    Map.of("k", idemKey), UUID.class);
            if (!existing.isEmpty()) {
                return getBookingDetail(existing.getFirst());
            }
        }

        if (!req.endTime().isAfter(req.startTime())) {
            throw ApiException.badRequest("End time must be after start time.");
        }
        if (Duration.between(req.startTime(), req.endTime()).toMinutes() < 15) {
            throw ApiException.badRequest("Minimum booking duration is 15 minutes.");
        }
        if (Duration.between(req.startTime(), req.endTime()).toHours() > 12) {
            throw ApiException.badRequest("Maximum single booking duration is 12 hours.");
        }
        if (req.startTime().isBefore(Instant.now().minus(Duration.ofMinutes(10)))) {
            throw ApiException.badRequest("Booking start time cannot be in the past.");
        }

        // Load port & station
        List<Map<String, Object>> portRows = jdbc.queryForList("""
                SELECT cp.id AS port_id, cp.station_id, cp.connector_type_id, cp.max_power_w, cp.status AS port_status,
                       COALESCE(cp.tariff_override_paise_per_kwh, s.base_tariff_paise_per_kwh) AS tariff_paise_per_kwh,
                       s.status AS station_status, s.station_type, s.parking_fee_paise, s.service_fee_paise, s.name AS station_name,
                       ct.code AS connector_code
                FROM charging_ports cp
                JOIN charging_stations s ON s.id = cp.station_id
                JOIN connector_types ct ON ct.id = cp.connector_type_id
                WHERE cp.id = :pid AND cp.station_id = :sid
                """, Map.of("pid", req.portId(), "sid", req.stationId()));

        if (portRows.isEmpty()) {
            throw ApiException.notFound("Selected charging port does not exist at this station.");
        }
        Map<String, Object> port = portRows.getFirst();
        if (!"ACTIVE".equals(port.get("station_status"))) {
            throw ApiException.badRequest("This charging station is not currently active for bookings.");
        }
        if ("FAULT".equals(port.get("port_status")) || "OFFLINE".equals(port.get("port_status"))) {
            throw ApiException.badRequest("Selected charging port is currently " + port.get("port_status") + ".");
        }

        // Validate vehicle compatibility if vehicle selected
        long estEnergyWh;
        if (req.vehicleId() != null) {
            List<Map<String, Object>> vehRows = jdbc.queryForList(
                    "SELECT id, battery_capacity_wh, max_ac_power_w, max_dc_power_w, model_name FROM vehicles WHERE id = :vid AND user_id = :uid AND active = TRUE",
                    Map.of("vid", req.vehicleId(), "uid", userId));
            if (vehRows.isEmpty()) {
                throw ApiException.notFound("Selected vehicle not found.");
            }
            Integer compatible = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM vehicle_connectors
                    WHERE vehicle_id = :vid AND connector_type_id = :ctid
                    """, Map.of("vid", req.vehicleId(), "ctid", port.get("connector_type_id")), Integer.class);
            if (compatible == null || compatible == 0) {
                throw ApiException.badRequest("Your selected vehicle (" + vehRows.getFirst().get("model_name") +
                        ") is not compatible with connector " + port.get("connector_code") + ".");
            }
            long cap = ((Number) vehRows.getFirst().get("battery_capacity_wh")).longValue();
            int portPow = ((Number) port.get("max_power_w")).intValue();
            double hrs = Duration.between(req.startTime(), req.endTime()).toMinutes() / 60.0;
            estEnergyWh = Math.min(cap, Math.round(portPow * hrs * 0.85));
        } else {
            int portPow = ((Number) port.get("max_power_w")).intValue();
            double hrs = Duration.between(req.startTime(), req.endTime()).toMinutes() / 60.0;
            estEnergyWh = Math.min(40000L, Math.round(portPow * hrs * 0.80));
        }

        long tariff = ((Number) port.get("tariff_paise_per_kwh")).longValue();
        long parking = ((Number) port.get("parking_fee_paise")).longValue();
        long service = ((Number) port.get("service_fee_paise")).longValue();
        int commissionBps = pricingService.resolveCommissionBps((String) port.get("station_type"));
        PricingService.BillBreakdown est = pricingService.calculate(estEnergyWh, tariff, parking, service, commissionBps);

        String bookingRef = "QCBK-" + (100000 + new Random().nextInt(900000));
        String qrToken = "QR-" + bookingRef + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        UUID bookingId;
        try {
            bookingId = jdbc.queryForObject("""
                    INSERT INTO bookings (
                        booking_reference, idempotency_key, driver_user_id, station_id, port_id, vehicle_id,
                        start_time, end_time, status,
                        agreed_tariff_paise_per_kwh, agreed_parking_fee_paise, agreed_service_fee_paise, agreed_commission_bps,
                        estimated_energy_wh, estimated_amount_paise, qr_code_token, expires_at
                    ) VALUES (
                        :ref, :idem, :uid, :sid, :pid, :vid,
                        :start, :end, 'CONFIRMED',
                        :tariff, :parking, :service, :commBps,
                        :estWh, :estAmt, :qr, :exp
                    ) RETURNING id
                    """, new MapSqlParameterSource()
                    .addValue("ref", bookingRef)
                    .addValue("idem", idemKey)
                    .addValue("uid", userId)
                    .addValue("sid", req.stationId())
                    .addValue("pid", req.portId())
                    .addValue("vid", req.vehicleId())
                    .addValue("start", Timestamp.from(req.startTime()))
                    .addValue("end", Timestamp.from(req.endTime()))
                    .addValue("tariff", tariff)
                    .addValue("parking", parking)
                    .addValue("service", service)
                    .addValue("commBps", commissionBps)
                    .addValue("estWh", estEnergyWh)
                    .addValue("estAmt", est.grossAmountPaise())
                    .addValue("qr", qrToken)
                    .addValue("exp", Timestamp.from(req.startTime().plus(Duration.ofMinutes(20)))), UUID.class);
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("BOOKING_SLOT_UNAVAILABLE",
                    "This charging port is already reserved for an overlapping time interval. Please select another slot.");
        }

        jdbc.update("""
                INSERT INTO booking_history (booking_id, from_status, to_status, changed_by, remarks)
                VALUES (:bid, NULL, 'CONFIRMED', :uid, 'Booking confirmed with locked tariff snapshot')
                """, new MapSqlParameterSource().addValue("bid", bookingId).addValue("uid", userId));

        jdbc.update("""
                INSERT INTO notifications (user_id, title, message, type, channel, reference_type, reference_id)
                VALUES (:uid, :title, :msg, 'BOOKING', 'IN_APP', 'BOOKING', :bid)
                """, new MapSqlParameterSource()
                .addValue("uid", userId)
                .addValue("title", "Booking Confirmed: " + bookingRef)
                .addValue("msg", "Your slot at " + port.get("station_name") + " is confirmed. Tariff locked at ₹" + String.format("%.2f", tariff / 100.0) + "/kWh.")
                .addValue("bid", bookingId));

        auditService.log("BOOKING_CREATED", "booking", "BOOKING", bookingId.toString(),
                "Created booking " + bookingRef, Map.of("stationId", req.stationId(), "portId", req.portId(), "tariffPaise", tariff));

        return getBookingDetail(bookingId);
    }

    public List<Map<String, Object>> listMyBookings(String status) {
        UUID userId = SecurityUtils.requireUserId();
        String sql = """
                SELECT b.id, b.booking_reference, b.start_time, b.end_time, b.status,
                       b.agreed_tariff_paise_per_kwh, b.estimated_energy_wh, b.estimated_amount_paise,
                       b.qr_code_token, b.checked_in_at, b.created_at,
                       s.id AS station_id, s.name AS station_name, s.area AS station_area, s.city AS station_city,
                       cp.id AS port_id, cp.port_label, cp.current_type, cp.max_power_w,
                       ct.code AS connector_code,
                       v.model_name AS vehicle_name, v.registration_number,
                       (SELECT id FROM charging_sessions cs WHERE cs.booking_id = b.id ORDER BY created_at DESC LIMIT 1) AS session_id
                FROM bookings b
                JOIN charging_stations s ON s.id = b.station_id
                JOIN charging_ports cp ON cp.id = b.port_id
                JOIN connector_types ct ON ct.id = cp.connector_type_id
                LEFT JOIN vehicles v ON v.id = b.vehicle_id
                WHERE b.driver_user_id = :uid
                """ + (status != null && !status.isBlank() ? " AND b.status = :status " : "") +
                " ORDER BY b.created_at DESC LIMIT 100";
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("uid", userId);
        if (status != null && !status.isBlank()) params.addValue("status", status.trim().toUpperCase());
        return jdbc.queryForList(sql, params);
    }

    public Map<String, Object> getBookingDetail(UUID bookingId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT b.*, s.name AS station_name, s.area AS station_area, s.city AS station_city,
                       s.address_line AS station_address,
                       ST_Y(s.location) AS latitude, ST_X(s.location) AS longitude,
                       cp.port_label, cp.current_type, cp.max_power_w, ct.code AS connector_code,
                       cd.id AS device_id, cd.device_code,
                       v.manufacturer_name, v.model_name AS vehicle_name, v.registration_number,
                       (SELECT id FROM charging_sessions cs WHERE cs.booking_id = b.id ORDER BY created_at DESC LIMIT 1) AS session_id
                FROM bookings b
                JOIN charging_stations s ON s.id = b.station_id
                JOIN charging_ports cp ON cp.id = b.port_id
                JOIN connector_types ct ON ct.id = cp.connector_type_id
                JOIN charging_devices cd ON cd.id = cp.device_id
                LEFT JOIN vehicles v ON v.id = b.vehicle_id
                WHERE b.id = :bid
                """, Map.of("bid", bookingId));
        if (rows.isEmpty()) throw ApiException.notFound("Booking not found.");
        Map<String, Object> out = new LinkedHashMap<>(rows.getFirst());
        out.put("qrCodeImage", qrCodeService.generatePngBase64((String) out.get("qr_code_token"), 220));
        out.put("history", jdbc.queryForList("""
                SELECT from_status, to_status, remarks, created_at FROM booking_history
                WHERE booking_id = :bid ORDER BY created_at DESC
                """, Map.of("bid", bookingId)));
        return out;
    }

    @Transactional
    public Map<String, Object> cancelBooking(UUID bookingId, CancelBookingRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        Map<String, Object> bk = jdbc.queryForMap("SELECT status, driver_user_id, booking_reference FROM bookings WHERE id = :id",
                Map.of("id", bookingId));
        if (!userId.equals(bk.get("driver_user_id")) && !SecurityUtils.requirePrincipal().isAdmin()) {
            throw ApiException.forbidden("You cannot cancel another user's booking.");
        }
        String status = (String) bk.get("status");
        if (!List.of("PENDING", "CONFIRMED", "CHECKED_IN").contains(status)) {
            throw ApiException.badRequest("Booking in status " + status + " cannot be cancelled.");
        }
        jdbc.update("""
                UPDATE bookings SET status = 'CANCELLED', cancelled_at = NOW(), cancellation_reason = :reason, updated_at = NOW()
                WHERE id = :id
                """, new MapSqlParameterSource().addValue("id", bookingId).addValue("reason", req == null ? "Cancelled by user" : req.reason()));
        jdbc.update("INSERT INTO booking_history (booking_id, from_status, to_status, changed_by, remarks) VALUES (:bid, :from, 'CANCELLED', :uid, :rem)",
                new MapSqlParameterSource().addValue("bid", bookingId).addValue("from", status).addValue("uid", userId).addValue("rem", req == null ? "Cancelled" : req.reason()));
        auditService.log("BOOKING_CANCELLED", "booking", "BOOKING", bookingId.toString(), "Cancelled booking " + bk.get("booking_reference"), null);
        return getBookingDetail(bookingId);
    }

    @Transactional
    public Map<String, Object> rescheduleBooking(UUID bookingId, RescheduleRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        Map<String, Object> bk = jdbc.queryForMap("SELECT * FROM bookings WHERE id = :id", Map.of("id", bookingId));
        if (!userId.equals(bk.get("driver_user_id"))) {
            throw ApiException.forbidden("Cannot reschedule another user's booking.");
        }
        if (!req.endTime().isAfter(req.startTime())) {
            throw ApiException.badRequest("End time must be after start time.");
        }
        try {
            jdbc.update("""
                    UPDATE bookings SET start_time = :s, end_time = :e, expires_at = :exp, updated_at = NOW()
                    WHERE id = :id
                    """, new MapSqlParameterSource()
                    .addValue("id", bookingId)
                    .addValue("s", Timestamp.from(req.startTime()))
                    .addValue("e", Timestamp.from(req.endTime()))
                    .addValue("exp", Timestamp.from(req.startTime().plus(Duration.ofMinutes(20)))));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("BOOKING_SLOT_UNAVAILABLE", "Requested new slot overlaps with an existing reservation.");
        }
        jdbc.update("INSERT INTO booking_history (booking_id, from_status, to_status, changed_by, remarks) VALUES (:bid, :st, :st, :uid, 'Booking rescheduled')",
                new MapSqlParameterSource().addValue("bid", bookingId).addValue("st", bk.get("status")).addValue("uid", userId));
        return getBookingDetail(bookingId);
    }

    @Transactional
    public Map<String, Object> checkIn(UUID bookingId, CheckInRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        Map<String, Object> bk = jdbc.queryForMap("SELECT status, driver_user_id, qr_code_token, booking_reference FROM bookings WHERE id = :id",
                Map.of("id", bookingId));
        if (!userId.equals(bk.get("driver_user_id")) && !SecurityUtils.requirePrincipal().isAdmin()) {
            throw ApiException.forbidden("Not authorized to check in for this booking.");
        }
        if (req != null && req.qrCodeToken() != null && !req.qrCodeToken().isBlank()
                && !req.qrCodeToken().equals(bk.get("qr_code_token"))) {
            throw ApiException.badRequest("Invalid QR check-in token.");
        }
        String status = (String) bk.get("status");
        if (!"CONFIRMED".equals(status) && !"CHECKED_IN".equals(status)) {
            throw ApiException.badRequest("Booking cannot be checked in from status " + status + ".");
        }
        jdbc.update("UPDATE bookings SET status = 'CHECKED_IN', checked_in_at = COALESCE(checked_in_at, NOW()), updated_at = NOW() WHERE id = :id",
                Map.of("id", bookingId));
        jdbc.update("INSERT INTO booking_history (booking_id, from_status, to_status, changed_by, remarks) VALUES (:bid, :from, 'CHECKED_IN', :uid, 'Simulated QR check-in verified')",
                new MapSqlParameterSource().addValue("bid", bookingId).addValue("from", status).addValue("uid", userId));
        return getBookingDetail(bookingId);
    }

    @Scheduled(fixedDelay = 300_000)
    @Transactional
    public void expireStaleBookings() {
        int expired = jdbc.update("""
                UPDATE bookings SET status = 'EXPIRED', updated_at = NOW()
                WHERE status = 'CONFIRMED' AND expires_at IS NOT NULL AND expires_at < NOW()
                """, Map.of());
        if (expired > 0) {
            log.info("Expired {} stale un-checked-in bookings", expired);
        }
    }
}
