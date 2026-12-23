package com.quickcharge.stations;

import com.quickcharge.common.ApiException;
import com.quickcharge.common.PageResponse;
import com.quickcharge.pricing.PricingService;
import com.quickcharge.security.SecurityUtils;
import com.quickcharge.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Array;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
public class StationService {

    private final NamedParameterJdbcTemplate jdbc;
    private final PricingService pricingService;

    public StationService(NamedParameterJdbcTemplate jdbc, PricingService pricingService) {
        this.jdbc = jdbc;
        this.pricingService = pricingService;
    }

    public record CostEstimateRequest(
            @NotNull @Min(1000) Long batteryCapacityWh,
            @NotNull @Min(0) @Max(99) Double currentPercent,
            @NotNull @Min(1) @Max(100) Double targetPercent,
            Integer vehicleMaxPowerW,
            Integer portPowerW,
            Long tariffPaisePerKwh
    ) {}

    public PageResponse<Map<String, Object>> searchStations(
            String query, Double lat, Double lng, Double radiusKm,
            String connectorCode, String currentType, Boolean availableNow,
            Boolean open24x7, Boolean hasSolar, Long maxTariffPaise,
            String corridor, String amenity, String vehicleCategory,
            Integer minPowerKw, int page, int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        boolean hasGeo = lat != null && lng != null;
        double safeLat = hasGeo ? lat : 18.5904;
        double safeLng = hasGeo ? lng : 73.7997;
        double safeRadiusMeters = (radiusKm == null || radiusKm <= 0 ? 50.0 : radiusKm) * 1000.0;

        UserPrincipal viewer = SecurityUtils.currentPrincipal().orElse(null);
        boolean isPrivileged = viewer != null && (viewer.isAdmin() || viewer.hasRole("FIELD_VERIFIER"));

        StringBuilder where = new StringBuilder(" WHERE s.status IN ('ACTIVE','OFFLINE','MAINTENANCE') ");
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("lat", safeLat)
                .addValue("lng", safeLng)
                .addValue("radiusM", safeRadiusMeters)
                .addValue("limit", safeSize)
                .addValue("offset", safePage * safeSize);

        if (query != null && !query.isBlank()) {
            where.append(" AND (s.name ILIKE :q OR s.area ILIKE :q OR s.city ILIKE :q OR s.corridor_tag ILIKE :q OR s.station_code ILIKE :q) ");
            params.addValue("q", "%" + query.trim() + "%");
        }
        if (hasGeo && radiusKm != null && radiusKm > 0) {
            where.append(" AND ST_DWithin(s.location::geography, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography, :radiusM) ");
        }
        if (open24x7 != null && open24x7) where.append(" AND s.is_open_24x7 = TRUE ");
        if (hasSolar != null && hasSolar) where.append(" AND s.has_solar = TRUE ");
        if (maxTariffPaise != null && maxTariffPaise > 0) {
            where.append(" AND s.base_tariff_paise_per_kwh <= :maxTariff ");
            params.addValue("maxTariff", maxTariffPaise);
        }
        if (corridor != null && !corridor.isBlank()) {
            where.append(" AND s.corridor_tag = :corridor ");
            params.addValue("corridor", corridor.trim());
        }
        if (vehicleCategory != null && !vehicleCategory.isBlank()) {
            where.append(" AND :vcat = ANY(s.supported_categories) ");
            params.addValue("vcat", vehicleCategory.trim().toUpperCase());
        }
        if (connectorCode != null && !connectorCode.isBlank()) {
            where.append("""
                     AND EXISTS (
                        SELECT 1 FROM charging_ports cp
                        JOIN connector_types ct ON ct.id = cp.connector_type_id
                        WHERE cp.station_id = s.id AND ct.code = :connCode
                     )
                    """);
            params.addValue("connCode", connectorCode.trim().toUpperCase());
        }
        if (currentType != null && !currentType.isBlank()) {
            where.append(" AND EXISTS (SELECT 1 FROM charging_ports cp WHERE cp.station_id = s.id AND cp.current_type = :currType) ");
            params.addValue("currType", currentType.trim().toUpperCase());
        }
        if (minPowerKw != null && minPowerKw > 0) {
            where.append(" AND EXISTS (SELECT 1 FROM charging_ports cp WHERE cp.station_id = s.id AND cp.max_power_w >= :minPowW) ");
            params.addValue("minPowW", minPowerKw * 1000);
        }
        if (availableNow != null && availableNow) {
            where.append(" AND EXISTS (SELECT 1 FROM charging_ports cp WHERE cp.station_id = s.id AND cp.status = 'AVAILABLE') ");
        }
        if (amenity != null && !amenity.isBlank()) {
            where.append(" AND EXISTS (SELECT 1 FROM station_amenities sa WHERE sa.station_id = s.id AND sa.amenity_code = :amenity) ");
            params.addValue("amenity", amenity.trim().toUpperCase());
        }

        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM charging_stations s " + where, params, Long.class);

        String orderBy = hasGeo ? " distance_km ASC, s.average_rating DESC " : " s.average_rating DESC, s.name ASC ";

        String sql = """
                SELECT s.id, s.station_code, s.name, s.slug, s.station_type, s.status,
                       s.is_verified, s.is_private_residential, s.is_open_24x7, s.has_solar,
                       s.area, s.city, s.district, s.state, s.pin_code, s.corridor_tag,
                       s.address_line, s.primary_image_url, s.average_rating, s.total_reviews,
                       s.parking_fee_paise, s.service_fee_paise, s.base_tariff_paise_per_kwh,
                       s.supported_categories,
                       ST_Y(CASE WHEN s.is_private_residential AND NOT :priv THEN s.approximate_location ELSE s.location END) AS latitude,
                       ST_X(CASE WHEN s.is_private_residential AND NOT :priv THEN s.approximate_location ELSE s.location END) AS longitude,
                       ROUND((ST_Distance(s.location::geography, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography) / 1000.0)::NUMERIC, 2) AS distance_km,
                       (SELECT COUNT(*) FROM charging_ports cp WHERE cp.station_id = s.id) AS total_ports,
                       (SELECT COUNT(*) FROM charging_ports cp WHERE cp.station_id = s.id AND cp.status = 'AVAILABLE') AS available_ports,
                       (SELECT MAX(cp.max_power_w) FROM charging_ports cp WHERE cp.station_id = s.id) AS max_power_w,
                       (SELECT COALESCE(json_agg(DISTINCT jsonb_build_object(
                           'code', ct.code, 'name', ct.name, 'currentType', ct.current_type
                       )), '[]'::json)
                        FROM charging_ports cp JOIN connector_types ct ON ct.id = cp.connector_type_id
                        WHERE cp.station_id = s.id) AS connectors_json,
                       (SELECT COALESCE(array_agg(DISTINCT cp.status), ARRAY[]::TEXT[])
                        FROM charging_ports cp WHERE cp.station_id = s.id) AS port_statuses,
                       (SELECT COALESCE(array_agg(DISTINCT sa.amenity_code), ARRAY[]::TEXT[])
                        FROM station_amenities sa WHERE sa.station_id = s.id) AS amenities
                FROM charging_stations s
                """ + where + " ORDER BY " + orderBy + " LIMIT :limit OFFSET :offset";

        params.addValue("priv", isPrivileged);

        List<Map<String, Object>> items = jdbc.query(sql, params, (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            boolean isPrivate = rs.getBoolean("is_private_residential");
            m.put("id", rs.getObject("id"));
            m.put("stationCode", rs.getString("station_code"));
            m.put("name", rs.getString("name"));
            m.put("slug", rs.getString("slug"));
            m.put("stationType", rs.getString("station_type"));
            m.put("status", rs.getString("status"));
            m.put("isVerified", rs.getBoolean("is_verified"));
            m.put("isPrivateResidential", isPrivate);
            m.put("locationMasked", isPrivate && !isPrivileged);
            m.put("isOpen24x7", rs.getBoolean("is_open_24x7"));
            m.put("hasSolar", rs.getBoolean("has_solar"));
            m.put("addressLine", isPrivate && !isPrivileged ? rs.getString("area") + " (Exact address shown after booking)" : rs.getString("address_line"));
            m.put("area", rs.getString("area"));
            m.put("city", rs.getString("city"));
            m.put("corridorTag", rs.getString("corridor_tag"));
            m.put("pinCode", rs.getString("pin_code"));
            m.put("latitude", rs.getDouble("latitude"));
            m.put("longitude", rs.getDouble("longitude"));
            m.put("distanceKm", rs.getDouble("distance_km"));
            m.put("primaryImageUrl", rs.getString("primary_image_url"));
            m.put("averageRating", rs.getBigDecimal("average_rating"));
            m.put("totalReviews", rs.getInt("total_reviews"));
            m.put("parkingFeePaise", rs.getLong("parking_fee_paise"));
            m.put("serviceFeePaise", rs.getLong("service_fee_paise"));
            m.put("baseTariffPaisePerKwh", rs.getLong("base_tariff_paise_per_kwh"));
            m.put("totalPorts", rs.getInt("total_ports"));
            m.put("availablePorts", rs.getInt("available_ports"));
            m.put("maxPowerW", rs.getInt("max_power_w"));
            m.put("markerStatus", computeMarkerStatus(rs.getString("status"), rs.getArray("port_statuses")));
            m.put("amenities", toList(rs.getArray("amenities")));
            m.put("supportedCategories", toList(rs.getArray("supported_categories")));
            m.put("connectorsJson", rs.getString("connectors_json"));
            return m;
        });

        return PageResponse.of(items, safePage, safeSize, total == null ? 0 : total);
    }

    public Map<String, Object> getStationDetail(UUID id) {
        UserPrincipal viewer = SecurityUtils.currentPrincipal().orElse(null);
        boolean isPrivileged = viewer != null && (viewer.isAdmin() || viewer.hasRole("FIELD_VERIFIER"));
        boolean hasConfirmedBooking = false;
        if (viewer != null && !isPrivileged) {
            Integer cnt = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM bookings
                    WHERE station_id = :sid AND driver_user_id = :uid AND status IN ('CONFIRMED','CHECKED_IN','ACTIVE','COMPLETED')
                    """, Map.of("sid", id, "uid", viewer.userId()), Integer.class);
            hasConfirmedBooking = cnt != null && cnt > 0;
        }
        boolean showExact = isPrivileged || hasConfirmedBooking;

        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT s.*, hp.business_name AS host_business_name, hp.host_type, hp.verification_status AS host_verification,
                       hp.average_rating AS host_rating, hp.total_sessions_hosted,
                       u.full_name AS host_name,
                       ST_Y(CASE WHEN s.is_private_residential AND NOT :exact THEN s.approximate_location ELSE s.location END) AS latitude,
                       ST_X(CASE WHEN s.is_private_residential AND NOT :exact THEN s.approximate_location ELSE s.location END) AS longitude
                FROM charging_stations s
                JOIN host_profiles hp ON hp.id = s.host_profile_id
                JOIN users u ON u.id = hp.user_id
                WHERE s.id = :id
                """, new MapSqlParameterSource().addValue("id", id).addValue("exact", showExact));

        if (rows.isEmpty()) {
            throw ApiException.notFound("Charging station not found.");
        }
        Map<String, Object> row = rows.getFirst();
        boolean isPrivate = Boolean.TRUE.equals(row.get("is_private_residential"));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", row.get("id"));
        result.put("stationCode", row.get("station_code"));
        result.put("name", row.get("name"));
        result.put("slug", row.get("slug"));
        result.put("description", row.get("description"));
        result.put("stationType", row.get("station_type"));
        result.put("status", row.get("status"));
        result.put("isVerified", row.get("is_verified"));
        result.put("isPrivateResidential", isPrivate);
        result.put("locationMasked", isPrivate && !showExact);
        result.put("isOpen24x7", row.get("is_open_24x7"));
        result.put("hasSolar", row.get("has_solar"));
        result.put("addressLine", isPrivate && !showExact ? row.get("area") + ", " + row.get("city") + " (Exact door address shared on booking confirmation)" : row.get("address_line"));
        result.put("area", row.get("area"));
        result.put("city", row.get("city"));
        result.put("district", row.get("district"));
        result.put("state", row.get("state"));
        result.put("pinCode", row.get("pin_code"));
        result.put("corridorTag", row.get("corridor_tag"));
        result.put("latitude", row.get("latitude"));
        result.put("longitude", row.get("longitude"));
        result.put("openingTime", String.valueOf(row.get("opening_time")));
        result.put("closingTime", String.valueOf(row.get("closing_time")));
        result.put("cancellationPolicy", row.get("cancellation_policy"));
        result.put("averageRating", row.get("average_rating"));
        result.put("totalReviews", row.get("total_reviews"));
        result.put("parkingFeePaise", row.get("parking_fee_paise"));
        result.put("serviceFeePaise", row.get("service_fee_paise"));
        result.put("baseTariffPaisePerKwh", row.get("base_tariff_paise_per_kwh"));
        result.put("primaryImageUrl", row.get("primary_image_url"));
        result.put("contactDisplayName", row.get("contact_display_name"));
        result.put("contactPhoneMasked", row.get("contact_phone_masked"));
        result.put("host", Map.of(
                "name", row.get("host_name"),
                "businessName", row.get("host_business_name") == null ? "" : row.get("host_business_name"),
                "hostType", row.get("host_type"),
                "verificationStatus", row.get("host_verification"),
                "rating", row.get("host_rating"),
                "totalSessionsHosted", row.get("total_sessions_hosted")
        ));

        result.put("images", jdbc.queryForList("""
                SELECT id, image_url, caption, is_primary FROM station_images
                WHERE station_id = :sid ORDER BY is_primary DESC, sort_order ASC
                """, Map.of("sid", id)));

        result.put("amenities", jdbc.queryForList("""
                SELECT amenity_code, label FROM station_amenities WHERE station_id = :sid ORDER BY label
                """, Map.of("sid", id)));

        result.put("availability", jdbc.queryForList("""
                SELECT day_of_week, is_open, open_time::text, close_time::text
                FROM station_availability WHERE station_id = :sid ORDER BY day_of_week
                """, Map.of("sid", id)));

        result.put("ports", jdbc.queryForList("""
                SELECT cp.id, cp.port_number, cp.port_label, cp.current_type, cp.max_power_w, cp.status,
                       COALESCE(cp.tariff_override_paise_per_kwh, :baseTariff) AS tariff_paise_per_kwh,
                       ct.code AS connector_code, ct.name AS connector_name, ct.standard_spec,
                       cd.id AS device_id, cd.device_code, cd.manufacturer, cd.model,
                       cd.serial_number, cd.protocol, cd.online_status, cd.is_simulated, cd.last_heartbeat_at
                FROM charging_ports cp
                JOIN connector_types ct ON ct.id = cp.connector_type_id
                JOIN charging_devices cd ON cd.id = cp.device_id
                WHERE cp.station_id = :sid
                ORDER BY cp.port_number
                """, new MapSqlParameterSource().addValue("sid", id).addValue("baseTariff", row.get("base_tariff_paise_per_kwh"))));

        if (viewer != null) {
            Integer fav = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM favourite_stations WHERE user_id = :uid AND station_id = :sid",
                    Map.of("uid", viewer.userId(), "sid", id), Integer.class);
            result.put("isFavourite", fav != null && fav > 0);
        } else {
            result.put("isFavourite", false);
        }

        return result;
    }

    public Map<String, Object> getAvailability(UUID stationId, LocalDate date) {
        LocalDate target = date == null ? LocalDate.now(ZoneId.of("Asia/Kolkata")) : date;
        Instant dayStart = target.atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant();
        Instant dayEnd = target.plusDays(1).atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant();

        List<Map<String, Object>> bookings = jdbc.queryForList("""
                SELECT port_id, start_time, end_time, status
                FROM bookings
                WHERE station_id = :sid
                  AND status IN ('PENDING','CONFIRMED','CHECKED_IN','ACTIVE')
                  AND start_time < :dayEnd AND end_time > :dayStart
                ORDER BY start_time
                """, new MapSqlParameterSource()
                .addValue("sid", stationId)
                .addValue("dayStart", java.sql.Timestamp.from(dayStart))
                .addValue("dayEnd", java.sql.Timestamp.from(dayEnd)));

        return Map.of("stationId", stationId, "date", target.toString(), "bookedSlots", bookings);
    }

    public List<Map<String, Object>> getReviews(UUID stationId) {
        return jdbc.queryForList("""
                SELECT r.id, r.rating, r.title, r.comment, r.is_verified_session, r.created_at,
                       u.full_name AS author_name,
                       rr.response_text AS host_response
                FROM reviews r
                JOIN users u ON u.id = r.user_id
                LEFT JOIN review_responses rr ON rr.review_id = r.id
                WHERE r.station_id = :sid AND r.status = 'PUBLISHED'
                ORDER BY r.created_at DESC
                LIMIT 50
                """, Map.of("sid", stationId));
    }

    @Transactional
    public Map<String, Object> toggleFavourite(UUID stationId, UUID userId) {
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM favourite_stations WHERE user_id = :uid AND station_id = :sid",
                Map.of("uid", userId, "sid", stationId), Integer.class);
        if (exists != null && exists > 0) {
            jdbc.update("DELETE FROM favourite_stations WHERE user_id = :uid AND station_id = :sid",
                    Map.of("uid", userId, "sid", stationId));
            return Map.of("isFavourite", false);
        }
        jdbc.update("INSERT INTO favourite_stations (user_id, station_id) VALUES (:uid, :sid)",
                Map.of("uid", userId, "sid", stationId));
        return Map.of("isFavourite", true);
    }

    public List<Map<String, Object>> listFavourites(UUID userId) {
        return jdbc.queryForList("""
                SELECT s.id, s.station_code, s.name, s.area, s.city, s.primary_image_url,
                       s.base_tariff_paise_per_kwh, s.average_rating, s.status, s.is_open_24x7,
                       (SELECT COUNT(*) FROM charging_ports cp WHERE cp.station_id = s.id AND cp.status = 'AVAILABLE') AS available_ports
                FROM favourite_stations fs
                JOIN charging_stations s ON s.id = fs.station_id
                WHERE fs.user_id = :uid
                ORDER BY fs.created_at DESC
                """, Map.of("uid", userId));
    }

    public Map<String, Object> estimateCost(UUID stationId, CostEstimateRequest req) {
        Map<String, Object> st = jdbc.queryForMap(
                "SELECT base_tariff_paise_per_kwh, parking_fee_paise, service_fee_paise, station_type FROM charging_stations WHERE id = :id",
                Map.of("id", stationId));
        if (req.targetPercent() <= req.currentPercent()) {
            throw ApiException.badRequest("Target battery percentage must be greater than current percentage.");
        }
        long tariff = req.tariffPaisePerKwh() != null ? req.tariffPaisePerKwh() : ((Number) st.get("base_tariff_paise_per_kwh")).longValue();
        long parking = ((Number) st.get("parking_fee_paise")).longValue();
        long service = ((Number) st.get("service_fee_paise")).longValue();

        long energyWh = Math.round(req.batteryCapacityWh() * ((req.targetPercent() - req.currentPercent()) / 100.0));
        int vMax = req.vehicleMaxPowerW() != null && req.vehicleMaxPowerW() > 0 ? req.vehicleMaxPowerW() : 7200;
        int pMax = req.portPowerW() != null && req.portPowerW() > 0 ? req.portPowerW() : 7400;
        int effectivePowerW = Math.min(vMax, pMax);
        // Include ~10% real-world charging taper/loss factor in estimate
        int estimatedMinutes = (int) Math.ceil((energyWh / (double) effectivePowerW) * 60.0 * 1.10);

        PricingService.BillBreakdown bill = pricingService.calculate(
                energyWh, tariff, parking, service, pricingService.resolveCommissionBps((String) st.get("station_type")));

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("isEstimate", true);
        resp.put("disclaimer", "Estimated values based on inputs. Actual billing uses validated cumulative meter readings.");
        resp.put("estimatedEnergyWh", energyWh);
        resp.put("estimatedEnergyKwh", Math.round(energyWh / 10.0) / 100.0);
        resp.put("effectivePowerKw", Math.round(effectivePowerW / 10.0) / 100.0);
        resp.put("estimatedDurationMinutes", estimatedMinutes);
        resp.put("tariffPaisePerKwh", tariff);
        resp.put("energyAmountPaise", bill.energyAmountPaise());
        resp.put("parkingFeePaise", bill.parkingFeePaise());
        resp.put("serviceFeePaise", bill.serviceFeePaise());
        resp.put("estimatedTotalPaise", bill.grossAmountPaise());
        return resp;
    }

    private String computeMarkerStatus(String stationStatus, Array portStatusesArr) {
        if ("OFFLINE".equals(stationStatus)) return "OFFLINE";
        if ("MAINTENANCE".equals(stationStatus)) return "FAULT";
        List<String> ps = toList(portStatusesArr);
        if (ps.contains("AVAILABLE")) return "AVAILABLE";
        if (ps.contains("OCCUPIED")) return "OCCUPIED";
        if (ps.contains("RESERVED")) return "RESERVED";
        if (ps.contains("FAULT")) return "FAULT";
        return "OFFLINE";
    }

    private List<String> toList(Array arr) {
        if (arr == null) return List.of();
        try {
            Object raw = arr.getArray();
            if (raw instanceof String[] sa) return Arrays.asList(sa);
            return List.of();
        } catch (Exception e) {
            return List.of();
        }
    }
}
