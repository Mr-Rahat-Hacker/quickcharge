package com.quickcharge.charging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quickcharge.audit.AuditService;
import com.quickcharge.common.ApiException;
import com.quickcharge.pricing.PricingService;
import com.quickcharge.security.SecurityUtils;
import com.quickcharge.telemetry.MqttBridgeService;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class ChargingService {

    private final NamedParameterJdbcTemplate jdbc;
    private final PricingService pricingService;
    private final MqttBridgeService mqttBridge;
    private final SimpMessagingTemplate wsTemplate;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public ChargingService(NamedParameterJdbcTemplate jdbc,
                           PricingService pricingService,
                           MqttBridgeService mqttBridge,
                           SimpMessagingTemplate wsTemplate,
                           AuditService auditService,
                           ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.pricingService = pricingService;
        this.mqttBridge = mqttBridge;
        this.wsTemplate = wsTemplate;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public record StartChargingRequest(UUID bookingId, UUID stationId, UUID portId, UUID vehicleId) {}

    public record StopChargingRequest(String stopReason) {}

    public record OfflineMeterReading(
            String eventId,
            int sequenceNumber,
            long meterWh,
            int powerW,
            double voltageV,
            double currentA,
            double temperatureC,
            double estimatedSocPercent,
            Instant recordedAt
    ) {}

    public record OfflineSyncBatchRequest(List<OfflineMeterReading> readings) {}

    @Transactional
    public Map<String, Object> startSession(StartChargingRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        UUID stationId = req.stationId();
        UUID portId = req.portId();
        UUID vehicleId = req.vehicleId();
        long tariff;
        long parking;
        long service;
        int commBps;

        if (req.bookingId() != null) {
            Map<String, Object> bk = jdbc.queryForMap("""
                    SELECT * FROM bookings WHERE id = :bid
                    """, Map.of("bid", req.bookingId()));
            if (!userId.equals(bk.get("driver_user_id")) && !SecurityUtils.requirePrincipal().isAdmin()) {
                throw ApiException.forbidden("Not authorized for this booking.");
            }
            stationId = (UUID) bk.get("station_id");
            portId = (UUID) bk.get("port_id");
            vehicleId = (UUID) bk.get("vehicle_id");
            tariff = ((Number) bk.get("agreed_tariff_paise_per_kwh")).longValue();
            parking = ((Number) bk.get("agreed_parking_fee_paise")).longValue();
            service = ((Number) bk.get("agreed_service_fee_paise")).longValue();
            commBps = ((Number) bk.get("agreed_commission_bps")).intValue();
            jdbc.update("UPDATE bookings SET status = 'ACTIVE', checked_in_at = COALESCE(checked_in_at, NOW()), updated_at = NOW() WHERE id = :bid",
                    Map.of("bid", req.bookingId()));
        } else {
            if (stationId == null || portId == null) {
                throw ApiException.badRequest("Provide either bookingId or stationId + portId.");
            }
            Map<String, Object> st = jdbc.queryForMap("""
                    SELECT s.base_tariff_paise_per_kwh, s.parking_fee_paise, s.service_fee_paise, s.station_type
                    FROM charging_stations s WHERE s.id = :sid
                    """, Map.of("sid", stationId));
            tariff = ((Number) st.get("base_tariff_paise_per_kwh")).longValue();
            parking = ((Number) st.get("parking_fee_paise")).longValue();
            service = ((Number) st.get("service_fee_paise")).longValue();
            commBps = pricingService.resolveCommissionBps((String) st.get("station_type"));
        }

        Map<String, Object> port = jdbc.queryForMap("""
                SELECT cp.id, cp.device_id, cp.max_power_w, cp.current_type,
                       cd.device_code, cd.last_meter_wh, cd.online_status,
                       s.host_profile_id
                FROM charging_ports cp
                JOIN charging_devices cd ON cd.id = cp.device_id
                JOIN charging_stations s ON s.id = cp.station_id
                WHERE cp.id = :pid AND cp.station_id = :sid
                """, Map.of("pid", portId, "sid", stationId));

        UUID deviceId = (UUID) port.get("device_id");
        UUID hostProfileId = (UUID) port.get("host_profile_id");
        String deviceCode = (String) port.get("device_code");
        long initialMeter = ((Number) port.get("last_meter_wh")).longValue();
        int powerW = ((Number) port.get("max_power_w")).intValue();

        String sessionRef = "QCS-" + (100000 + new Random().nextInt(900000));
        UUID sessionId = jdbc.queryForObject("""
                INSERT INTO charging_sessions (
                    session_reference, booking_id, driver_user_id, host_profile_id, station_id, port_id, device_id, vehicle_id,
                    status, authorized_at, started_at, initial_meter_wh, current_meter_wh,
                    estimated_soc_start, estimated_soc_current, is_soc_simulated,
                    current_power_w, current_voltage_v, current_ampere_a, device_temperature_c, network_status,
                    agreed_tariff_paise_per_kwh, agreed_parking_fee_paise, agreed_service_fee_paise, agreed_commission_bps,
                    gross_amount_paise
                ) VALUES (
                    :ref, :bid, :uid, :hpid, :sid, :pid, :did, :vid,
                    'CHARGING', NOW(), NOW(), :initWh, :initWh,
                    25.00, 25.00, TRUE,
                    :powW, :volt, :amp, 33.5, 'ONLINE',
                    :tariff, :parking, :service, :commBps,
                    :initFee
                ) RETURNING id
                """, new MapSqlParameterSource()
                .addValue("ref", sessionRef)
                .addValue("bid", req.bookingId())
                .addValue("uid", userId)
                .addValue("hpid", hostProfileId)
                .addValue("sid", stationId)
                .addValue("pid", portId)
                .addValue("did", deviceId)
                .addValue("vid", vehicleId)
                .addValue("initWh", initialMeter)
                .addValue("powW", Math.min(powerW, 22000))
                .addValue("volt", "DC".equals(port.get("current_type")) ? 400.0 : 231.0)
                .addValue("amp", Math.round((Math.min(powerW, 22000) / ("DC".equals(port.get("current_type")) ? 400.0 : 231.0)) * 10) / 10.0)
                .addValue("tariff", tariff)
                .addValue("parking", parking)
                .addValue("service", service)
                .addValue("commBps", commBps)
                .addValue("initFee", parking + service), UUID.class);

        jdbc.update("UPDATE charging_ports SET status = 'OCCUPIED', last_status_change_at = NOW() WHERE id = :pid",
                Map.of("pid", portId));

        jdbc.update("""
                INSERT INTO meter_readings (event_id, session_id, device_id, sequence_number, meter_wh, delta_wh, power_w, voltage_v, current_a, temperature_c, estimated_soc_percent, source, recorded_at)
                VALUES (:eid, :sid, :did, 1, :mwh, 0, :pw, :v, :a, 33.5, 25.0, 'SIMULATED_DEVICE', NOW())
                """, new MapSqlParameterSource()
                .addValue("eid", "MR-" + sessionRef + "-1")
                .addValue("sid", sessionId)
                .addValue("did", deviceId)
                .addValue("mwh", initialMeter)
                .addValue("pw", Math.min(powerW, 22000))
                .addValue("v", "DC".equals(port.get("current_type")) ? 400.0 : 231.0)
                .addValue("a", Math.round((Math.min(powerW, 22000) / ("DC".equals(port.get("current_type")) ? 400.0 : 231.0)) * 10) / 10.0));

        jdbc.update("""
                INSERT INTO charging_session_events (event_id, session_id, event_type, from_status, to_status, payload)
                VALUES (:eid, :sid, 'SESSION_STARTED', 'AUTHORIZED', 'CHARGING', CAST(:pl AS jsonb))
                """, new MapSqlParameterSource()
                .addValue("eid", "EVT-" + sessionRef + "-START")
                .addValue("sid", sessionId)
                .addValue("pl", "{\"simulated\":true,\"initialMeterWh\":" + initialMeter + "}"));

        // Publish MQTT start command to virtual charger
        mqttBridge.publishCommand(deviceCode, "START_CHARGING", sessionId, Map.of("maxPowerW", powerW, "initialMeterWh", initialMeter));

        auditService.log("CHARGING_STARTED", "charging", "SESSION", sessionId.toString(),
                "Started virtual charging session " + sessionRef, Map.of("deviceCode", deviceCode, "initialMeterWh", initialMeter));

        Map<String, Object> detail = getSession(sessionId);
        wsTemplate.convertAndSend("/topic/sessions/" + sessionId, detail);
        return detail;
    }

    @Transactional
    public Map<String, Object> stopSession(UUID sessionId, StopChargingRequest req) {
        Map<String, Object> s = jdbc.queryForMap("""
                SELECT cs.*, cd.device_code FROM charging_sessions cs
                JOIN charging_devices cd ON cd.id = cs.device_id
                WHERE cs.id = :id
                """, Map.of("id", sessionId));

        String status = (String) s.get("status");
        if ("COMPLETED".equals(status) || "STOPPED".equals(status)) {
            return getSession(sessionId);
        }

        long initialWh = ((Number) s.get("initial_meter_wh")).longValue();
        long currentWh = ((Number) s.get("current_meter_wh")).longValue();
        // Ensure a meaningful demo meter delta if user stops immediately after starting (<250 Wh)
        long finalWh = Math.max(currentWh, initialWh + 1250L);
        long energyWh = finalWh - initialWh;

        long tariff = ((Number) s.get("agreed_tariff_paise_per_kwh")).longValue();
        long parking = ((Number) s.get("agreed_parking_fee_paise")).longValue();
        long service = ((Number) s.get("agreed_service_fee_paise")).longValue();
        int commBps = ((Number) s.get("agreed_commission_bps")).intValue();

        PricingService.BillBreakdown bill = pricingService.calculate(energyWh, tariff, parking, service, commBps);
        String reason = (req != null && req.stopReason() != null && !req.stopReason().isBlank()) ? req.stopReason() : "USER_STOPPED";

        jdbc.update("""
                UPDATE charging_sessions
                SET status = 'COMPLETED', ended_at = NOW(), final_meter_wh = :fwh, current_meter_wh = :fwh,
                    energy_consumed_wh = :ewh, current_power_w = 0, current_ampere_a = 0,
                    energy_amount_paise = :eamt, gross_amount_paise = :gross,
                    platform_commission_paise = :comm, host_settlement_paise = :hnet,
                    stop_reason = :reason, reconciled = TRUE, last_synced_at = NOW(), updated_at = NOW()
                WHERE id = :id
                """, new MapSqlParameterSource()
                .addValue("id", sessionId)
                .addValue("fwh", finalWh)
                .addValue("ewh", energyWh)
                .addValue("eamt", bill.energyAmountPaise())
                .addValue("gross", bill.grossAmountPaise())
                .addValue("comm", bill.platformCommissionPaise())
                .addValue("hnet", bill.hostSettlementPaise())
                .addValue("reason", reason));

        jdbc.update("UPDATE charging_devices SET last_meter_wh = GREATEST(last_meter_wh, :fwh), updated_at = NOW() WHERE id = :did",
                new MapSqlParameterSource().addValue("fwh", finalWh).addValue("did", s.get("device_id")));
        jdbc.update("UPDATE charging_ports SET status = 'AVAILABLE', last_status_change_at = NOW() WHERE id = :pid",
                Map.of("pid", s.get("port_id")));
        if (s.get("booking_id") != null) {
            jdbc.update("UPDATE bookings SET status = 'COMPLETED', updated_at = NOW() WHERE id = :bid",
                    Map.of("bid", s.get("booking_id")));
        }

        Integer seq = jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number), 0) + 1 FROM meter_readings WHERE session_id = :sid",
                Map.of("sid", sessionId), Integer.class);
        jdbc.update("""
                INSERT INTO meter_readings (event_id, session_id, device_id, sequence_number, meter_wh, delta_wh, power_w, voltage_v, current_a, temperature_c, estimated_soc_percent, source, recorded_at)
                VALUES (:eid, :sid, :did, :seq, :fwh, :delta, 0, 230.0, 0.0, 34.0, :soc, 'SIMULATED_DEVICE', NOW())
                """, new MapSqlParameterSource()
                .addValue("eid", "MR-" + s.get("session_reference") + "-STOP-" + seq)
                .addValue("sid", sessionId)
                .addValue("did", s.get("device_id"))
                .addValue("seq", seq)
                .addValue("fwh", finalWh)
                .addValue("delta", Math.max(0L, finalWh - currentWh))
                .addValue("soc", s.get("estimated_soc_current")));

        mqttBridge.publishCommand((String) s.get("device_code"), "STOP_CHARGING", sessionId, Map.of("reason", reason, "finalMeterWh", finalWh));
        auditService.log("CHARGING_STOPPED", "charging", "SESSION", sessionId.toString(),
                "Stopped session " + s.get("session_reference") + " (" + energyWh + " Wh)",
                Map.of("grossPaise", bill.grossAmountPaise(), "commissionPaise", bill.platformCommissionPaise()));

        Map<String, Object> detail = getSession(sessionId);
        wsTemplate.convertAndSend("/topic/sessions/" + sessionId, detail);
        return detail;
    }

    @Transactional
    public Map<String, Object> simulateNetworkFailure(UUID sessionId) {
        jdbc.update("UPDATE charging_sessions SET network_status = 'OFFLINE', status = CASE WHEN status = 'CHARGING' THEN 'SYNC_PENDING' ELSE status END, updated_at = NOW() WHERE id = :id",
                Map.of("id", sessionId));
        jdbc.update("""
                INSERT INTO charging_session_events (event_id, session_id, event_type, payload)
                VALUES (:eid, :sid, 'NETWORK_INTERRUPTED', '{"reason":"Simulated rural connectivity drop"}'::jsonb)
                """, new MapSqlParameterSource().addValue("eid", "EVT-OFF-" + UUID.randomUUID()).addValue("sid", sessionId));
        Map<String, Object> detail = getSession(sessionId);
        wsTemplate.convertAndSend("/topic/sessions/" + sessionId, detail);
        return detail;
    }

    @Transactional
    public Map<String, Object> syncOfflineReadings(UUID sessionId, OfflineSyncBatchRequest req) {
        Map<String, Object> s = jdbc.queryForMap("SELECT * FROM charging_sessions WHERE id = :id", Map.of("id", sessionId));
        UUID deviceId = (UUID) s.get("device_id");
        long initialWh = ((Number) s.get("initial_meter_wh")).longValue();
        long highestWh = ((Number) s.get("current_meter_wh")).longValue();
        int accepted = 0;
        int duplicates = 0;
        int anomalies = 0;

        if (req.readings() != null) {
            for (OfflineMeterReading r : req.readings()) {
                Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM meter_readings WHERE event_id = :eid",
                        Map.of("eid", r.eventId()), Integer.class);
                if (exists != null && exists > 0) {
                    duplicates++;
                    continue;
                }
                boolean valid = r.meterWh() >= highestWh;
                String note = valid ? null : "Unexpected meter rollback detected; flagged for manual review";
                if (!valid) {
                    anomalies++;
                    jdbc.update("""
                            INSERT INTO anomaly_alerts (alert_code, alert_type, severity, station_id, device_id, session_id, description, evidence)
                            VALUES (:code, 'METER_RESET', 'HIGH', :sid, :did, :sessId, :desc, CAST(:ev AS jsonb))
                            """, new MapSqlParameterSource()
                            .addValue("code", "QCANOM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                            .addValue("sid", s.get("station_id"))
                            .addValue("did", deviceId)
                            .addValue("sessId", sessionId)
                            .addValue("desc", "Offline sync reported lower meter reading (" + r.meterWh() + " Wh < " + highestWh + " Wh). Flagged for manual review.")
                            .addValue("ev", "{\"reportedWh\":" + r.meterWh() + ",\"previousWh\":" + highestWh + "}"));
                }
                long delta = Math.max(0L, r.meterWh() - highestWh);
                jdbc.update("""
                        INSERT INTO meter_readings (event_id, session_id, device_id, sequence_number, meter_wh, delta_wh, power_w, voltage_v, current_a, temperature_c, estimated_soc_percent, source, is_valid, validation_note, recorded_at)
                        VALUES (:eid, :sess, :did, :seq, :mwh, :delta, :pw, :v, :a, :t, :soc, 'OFFLINE_SYNC', :valid, :note, :rec)
                        """, new MapSqlParameterSource()
                        .addValue("eid", r.eventId()).addValue("sess", sessionId).addValue("did", deviceId)
                        .addValue("seq", r.sequenceNumber()).addValue("mwh", r.meterWh()).addValue("delta", delta)
                        .addValue("pw", r.powerW()).addValue("v", r.voltageV()).addValue("a", r.currentA())
                        .addValue("t", r.temperatureC()).addValue("soc", r.estimatedSocPercent())
                        .addValue("valid", valid).addValue("note", note)
                        .addValue("rec", java.sql.Timestamp.from(r.recordedAt() == null ? Instant.now() : r.recordedAt())));

                jdbc.update("""
                        INSERT INTO offline_sync_events (event_id, device_id, session_id, event_type, payload, sync_status, client_recorded_at, server_processed_at)
                        VALUES (:eid, :did, :sess, 'METER_READING', CAST(:pl AS jsonb), :st, :rec, NOW())
                        ON CONFLICT (event_id) DO NOTHING
                        """, new MapSqlParameterSource()
                        .addValue("eid", r.eventId()).addValue("did", deviceId).addValue("sess", sessionId)
                        .addValue("pl", writeJson(r))
                        .addValue("st", valid ? "PROCESSED" : "CONFLICT")
                        .addValue("rec", java.sql.Timestamp.from(r.recordedAt() == null ? Instant.now() : r.recordedAt())));

                if (valid) {
                    highestWh = r.meterWh();
                    accepted++;
                }
            }
        }

        long consumedWh = Math.max(0L, highestWh - initialWh);
        PricingService.BillBreakdown bill = pricingService.calculate(
                consumedWh,
                ((Number) s.get("agreed_tariff_paise_per_kwh")).longValue(),
                ((Number) s.get("agreed_parking_fee_paise")).longValue(),
                ((Number) s.get("agreed_service_fee_paise")).longValue(),
                ((Number) s.get("agreed_commission_bps")).intValue()
        );

        jdbc.update("""
                UPDATE charging_sessions
                SET network_status = 'ONLINE',
                    status = CASE WHEN status = 'SYNC_PENDING' THEN 'CHARGING' ELSE status END,
                    current_meter_wh = :mwh, energy_consumed_wh = :ewh,
                    energy_amount_paise = :eamt, gross_amount_paise = :gross,
                    platform_commission_paise = :comm, host_settlement_paise = :hnet,
                    last_synced_at = NOW(), reconciled = TRUE, updated_at = NOW()
                WHERE id = :id
                """, new MapSqlParameterSource()
                .addValue("id", sessionId).addValue("mwh", highestWh).addValue("ewh", consumedWh)
                .addValue("eamt", bill.energyAmountPaise()).addValue("gross", bill.grossAmountPaise())
                .addValue("comm", bill.platformCommissionPaise()).addValue("hnet", bill.hostSettlementPaise()));

        Map<String, Object> detail = getSession(sessionId);
        detail.put("syncSummary", Map.of("accepted", accepted, "duplicatesSkipped", duplicates, "anomaliesFlagged", anomalies));
        wsTemplate.convertAndSend("/topic/sessions/" + sessionId, detail);
        return detail;
    }

    /**
     * Generates realistic live simulated telemetry every 4 seconds for active ONLINE sessions.
     */
    @Scheduled(fixedRate = 4000)
    @Transactional
    public void tickActiveSessions() {
        List<Map<String, Object>> active = jdbc.queryForList("""
                SELECT id, session_reference, device_id, initial_meter_wh, current_meter_wh,
                       current_power_w, estimated_soc_current, device_temperature_c,
                       agreed_tariff_paise_per_kwh, agreed_parking_fee_paise, agreed_service_fee_paise, agreed_commission_bps
                FROM charging_sessions
                WHERE status = 'CHARGING' AND network_status = 'ONLINE'
                """, Map.of());

        for (Map<String, Object> s : active) {
            UUID sid = (UUID) s.get("id");
            int powerW = Math.max(3300, ((Number) s.get("current_power_w")).intValue());
            // Accelerated simulation tick (~30 seconds of charging energy per 4s tick so users see live progress)
            long deltaWh = Math.max(80L, Math.round(powerW * (30.0 / 3600.0)));
            long newMeter = ((Number) s.get("current_meter_wh")).longValue() + deltaWh;
            long initWh = ((Number) s.get("initial_meter_wh")).longValue();
            long energyWh = newMeter - initWh;
            double soc = Math.min(99.0, ((Number) s.get("estimated_soc_current")).doubleValue() + 0.65);
            double temp = Math.min(48.0, ((Number) s.get("device_temperature_c")).doubleValue() + (Math.random() * 0.4 - 0.1));

            PricingService.BillBreakdown bill = pricingService.calculate(
                    energyWh,
                    ((Number) s.get("agreed_tariff_paise_per_kwh")).longValue(),
                    ((Number) s.get("agreed_parking_fee_paise")).longValue(),
                    ((Number) s.get("agreed_service_fee_paise")).longValue(),
                    ((Number) s.get("agreed_commission_bps")).intValue()
            );

            jdbc.update("""
                    UPDATE charging_sessions
                    SET current_meter_wh = :mwh, energy_consumed_wh = :ewh,
                        estimated_soc_current = :soc, device_temperature_c = :temp,
                        energy_amount_paise = :eamt, gross_amount_paise = :gross,
                        platform_commission_paise = :comm, host_settlement_paise = :hnet,
                        last_synced_at = NOW(), updated_at = NOW()
                    WHERE id = :id
                    """, new MapSqlParameterSource()
                    .addValue("id", sid).addValue("mwh", newMeter).addValue("ewh", energyWh)
                    .addValue("soc", Math.round(soc * 100.0) / 100.0)
                    .addValue("temp", Math.round(temp * 10.0) / 10.0)
                    .addValue("eamt", bill.energyAmountPaise()).addValue("gross", bill.grossAmountPaise())
                    .addValue("comm", bill.platformCommissionPaise()).addValue("hnet", bill.hostSettlementPaise()));

            Integer seq = jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number), 0) + 1 FROM meter_readings WHERE session_id = :sid",
                    Map.of("sid", sid), Integer.class);
            jdbc.update("""
                    INSERT INTO meter_readings (event_id, session_id, device_id, sequence_number, meter_wh, delta_wh, power_w, voltage_v, current_a, temperature_c, estimated_soc_percent, source, recorded_at)
                    VALUES (:eid, :sid, :did, :seq, :mwh, :delta, :pw, 230.4, :amp, :temp, :soc, 'SIMULATED_DEVICE', NOW())
                    """, new MapSqlParameterSource()
                    .addValue("eid", "MR-" + s.get("session_reference") + "-" + seq)
                    .addValue("sid", sid).addValue("did", s.get("device_id"))
                    .addValue("seq", seq).addValue("mwh", newMeter).addValue("delta", deltaWh)
                    .addValue("pw", powerW).addValue("amp", Math.round((powerW / 230.4) * 10.0) / 10.0)
                    .addValue("temp", Math.round(temp * 10.0) / 10.0)
                    .addValue("soc", Math.round(soc * 100.0) / 100.0));

            wsTemplate.convertAndSend("/topic/sessions/" + sid, getSession(sid));
        }
    }

    public Map<String, Object> getSession(UUID sessionId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT cs.*, s.name AS station_name, s.area AS station_area, s.city AS station_city,
                       cp.port_label, cp.current_type, cp.max_power_w,
                       cd.device_code, cd.online_status AS device_status, cd.protocol, cd.is_simulated,
                       v.manufacturer_name, v.model_name AS vehicle_name, v.registration_number, v.battery_capacity_wh,
                       (SELECT id FROM payments p WHERE p.session_id = cs.id AND p.status = 'SUCCESS' LIMIT 1) AS payment_id,
                       (SELECT id FROM invoices inv WHERE inv.session_id = cs.id LIMIT 1) AS invoice_id
                FROM charging_sessions cs
                JOIN charging_stations s ON s.id = cs.station_id
                JOIN charging_ports cp ON cp.id = cs.port_id
                JOIN charging_devices cd ON cd.id = cs.device_id
                LEFT JOIN vehicles v ON v.id = cs.vehicle_id
                WHERE cs.id = :id
                """, Map.of("id", sessionId));
        if (rows.isEmpty()) throw ApiException.notFound("Charging session not found.");
        return new LinkedHashMap<>(rows.getFirst());
    }

    public List<Map<String, Object>> getReadings(UUID sessionId) {
        return jdbc.queryForList("""
                SELECT id, event_id, sequence_number, meter_wh, delta_wh, power_w, voltage_v, current_a,
                       temperature_c, estimated_soc_percent, source, is_valid, validation_note, recorded_at
                FROM meter_readings WHERE session_id = :sid ORDER BY sequence_number ASC
                """, Map.of("sid", sessionId));
    }

    public List<Map<String, Object>> getHistory() {
        UUID userId = SecurityUtils.requireUserId();
        return jdbc.queryForList("""
                SELECT cs.id, cs.session_reference, cs.status, cs.started_at, cs.ended_at,
                       cs.energy_consumed_wh, cs.gross_amount_paise, cs.agreed_tariff_paise_per_kwh,
                       cs.network_status, s.name AS station_name, s.area AS station_area,
                       (SELECT p.status FROM payments p WHERE p.session_id = cs.id ORDER BY p.created_at DESC LIMIT 1) AS payment_status,
                       (SELECT inv.id FROM invoices inv WHERE inv.session_id = cs.id LIMIT 1) AS invoice_id
                FROM charging_sessions cs
                JOIN charging_stations s ON s.id = cs.station_id
                WHERE cs.driver_user_id = :uid
                ORDER BY cs.created_at DESC LIMIT 100
                """, Map.of("uid", userId));
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }
}
