package com.quickcharge.administration;

import com.quickcharge.audit.AuditService;
import com.quickcharge.common.ApiException;
import com.quickcharge.security.SecurityUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final NamedParameterJdbcTemplate jdbc;
    private final AuditService auditService;

    public AdminController(NamedParameterJdbcTemplate jdbc, AuditService auditService) {
        this.jdbc = jdbc;
        this.auditService = auditService;
    }

    public record DecisionRequest(String remarks) {}
    public record StatusToggleRequest(String status) {}
    public record AnomalyReviewRequest(String status, String reviewNotes) {}
    public record UpdateSettingRequest(String value) {}

    @GetMapping("/dashboard")
    public Map<String, Object> executiveDashboard() {
        Map<String, Object> kpis = jdbc.queryForMap("""
                SELECT
                    (SELECT COUNT(*) FROM users) AS total_users,
                    (SELECT COUNT(*) FROM host_profiles) AS total_hosts,
                    (SELECT COUNT(*) FROM charging_stations WHERE status = 'ACTIVE') AS active_stations,
                    (SELECT COUNT(*) FROM host_applications WHERE status IN ('SUBMITTED','DOCUMENT_REVIEW','FIELD_VERIFICATION_PENDING','TECHNICAL_INSPECTION_PENDING','INSTALLATION_PENDING')) AS pending_approvals,
                    (SELECT COUNT(*) FROM charging_sessions WHERE status IN ('CHARGING','STARTING','SYNC_PENDING')) AS active_sessions,
                    (SELECT COUNT(*) FROM charging_devices WHERE online_status = 'ONLINE') AS online_devices,
                    (SELECT COUNT(*) FROM charging_devices WHERE online_status = 'OFFLINE') AS offline_devices,
                    (SELECT COUNT(*) FROM charging_devices WHERE online_status = 'FAULTED') AS faulted_devices,
                    COALESCE((SELECT SUM(energy_consumed_wh) FROM charging_sessions WHERE status = 'COMPLETED'), 0) AS total_energy_wh,
                    COALESCE((SELECT SUM(gross_amount_paise) FROM payments WHERE status = 'SUCCESS'), 0) AS gross_transaction_value_paise,
                    COALESCE((SELECT SUM(platform_commission_paise) FROM payments WHERE status = 'SUCCESS'), 0) AS platform_revenue_paise,
                    COALESCE((SELECT SUM(net_earning_paise) FROM host_earnings WHERE status = 'PENDING_SETTLEMENT'), 0) AS pending_settlements_paise,
                    (SELECT COUNT(*) FROM disputes WHERE status IN ('OPEN','UNDER_REVIEW')) AS open_disputes,
                    (SELECT COUNT(*) FROM anomaly_alerts WHERE status = 'OPEN_REVIEW') AS open_anomalies,
                    (SELECT COUNT(*) FROM support_tickets WHERE status IN ('OPEN','IN_PROGRESS')) AS open_tickets
                """, Map.of());

        List<Map<String, Object>> revenueByCorridor = jdbc.queryForList("""
                SELECT s.corridor_tag AS name,
                       COUNT(p.id) AS sessions,
                       COALESCE(SUM(p.gross_amount_paise), 0) AS gtv_paise,
                       COALESCE(SUM(p.platform_commission_paise), 0) AS revenue_paise
                FROM charging_stations s
                LEFT JOIN payments p ON p.station_id = s.id AND p.status = 'SUCCESS'
                GROUP BY s.corridor_tag
                ORDER BY gtv_paise DESC
                """, Map.of());

        List<Map<String, Object>> stationStatusCounts = jdbc.queryForList("""
                SELECT online_status AS name, COUNT(*) AS value
                FROM charging_devices GROUP BY online_status ORDER BY value DESC
                """, Map.of());

        List<Map<String, Object>> dailyTrend = jdbc.queryForList("""
                SELECT to_char(date_trunc('day', paid_at), 'DD Mon') AS label,
                       COALESCE(SUM(gross_amount_paise), 0) AS gtv_paise,
                       COALESCE(SUM(platform_commission_paise), 0) AS revenue_paise,
                       COUNT(*) AS transactions
                FROM payments WHERE status = 'SUCCESS' AND paid_at IS NOT NULL
                GROUP BY date_trunc('day', paid_at)
                ORDER BY date_trunc('day', paid_at) ASC
                LIMIT 14
                """, Map.of());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kpis", kpis);
        out.put("revenueByCorridor", revenueByCorridor);
        out.put("deviceStatusCounts", stationStatusCounts);
        out.put("dailyTrend", dailyTrend);
        return out;
    }

    @GetMapping("/users")
    public List<Map<String, Object>> users(@RequestParam(required = false) String q) {
        String sql = """
                SELECT u.id, u.email, u.mobile_number, u.full_name, u.status, u.email_verified,
                       u.last_login_at, u.created_at,
                       COALESCE(array_agg(r.code) FILTER (WHERE r.code IS NOT NULL), ARRAY[]::TEXT[]) AS roles
                FROM users u
                LEFT JOIN user_roles ur ON ur.user_id = u.id
                LEFT JOIN roles r ON r.id = ur.role_id
                """ + (q != null && !q.isBlank() ? " WHERE u.email ILIKE :q OR u.full_name ILIKE :q " : "") +
                " GROUP BY u.id ORDER BY u.created_at DESC LIMIT 100";
        return jdbc.queryForList(sql, q == null ? Map.of() : Map.of("q", "%" + q.trim() + "%"));
    }

    @PostMapping("/users/{id}/status")
    @Transactional
    public Map<String, Object> updateUserStatus(@PathVariable UUID id, @RequestBody StatusToggleRequest req) {
        String st = req.status().toUpperCase();
        if (!List.of("ACTIVE", "SUSPENDED", "DEACTIVATED").contains(st)) throw ApiException.badRequest("Invalid status");
        jdbc.update("UPDATE users SET status = :st, updated_at = NOW() WHERE id = :id", Map.of("st", st, "id", id));
        auditService.log("USER_STATUS_CHANGED", "users", "USER", id.toString(), "User status changed to " + st, null);
        return Map.of("success", true, "status", st);
    }

    @GetMapping("/hosts")
    public List<Map<String, Object>> hosts() {
        return jdbc.queryForList("""
                SELECT hp.*, u.full_name, u.email, u.mobile_number,
                       (SELECT COUNT(*) FROM charging_stations s WHERE s.host_profile_id = hp.id) AS station_count
                FROM host_profiles hp JOIN users u ON u.id = hp.user_id
                ORDER BY hp.total_earnings_paise DESC
                """, Map.of());
    }

    @GetMapping("/applications")
    public List<Map<String, Object>> applications(@RequestParam(required = false) String status) {
        String sql = """
                SELECT ha.*, (SELECT COUNT(*) FROM host_documents hd WHERE hd.application_id = ha.id) AS document_count
                FROM host_applications ha
                """ + (status != null && !status.isBlank() ? " WHERE ha.status = :st " : "") +
                " ORDER BY ha.created_at DESC LIMIT 100";
        return jdbc.queryForList(sql, status == null ? Map.of() : Map.of("st", status.toUpperCase()));
    }

    @PostMapping("/applications/{id}/approve")
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> approveApplication(@PathVariable UUID id,
                                                  @RequestBody(required = false) DecisionRequest req) {
        UUID adminId = SecurityUtils.requireUserId();
        Map<String, Object> app = jdbc.queryForMap("SELECT * FROM host_applications WHERE id = :id", Map.of("id", id));
        UUID applicantId = (UUID) app.get("applicant_user_id");

        // Ensure host role & profile
        jdbc.update("""
                INSERT INTO user_roles (user_id, role_id)
                SELECT :uid, id FROM roles WHERE code = 'CHARGING_HOST' ON CONFLICT DO NOTHING
                """, Map.of("uid", applicantId));

        UUID hostProfileId = (UUID) app.get("host_profile_id");
        if (hostProfileId == null) {
            List<UUID> existing = jdbc.queryForList("SELECT id FROM host_profiles WHERE user_id = :uid", Map.of("uid", applicantId), UUID.class);
            hostProfileId = existing.isEmpty()
                    ? jdbc.queryForObject("""
                        INSERT INTO host_profiles (user_id, host_type, business_name, business_category, verification_status)
                        VALUES (:uid, :ht, :bn, :bc, 'VERIFIED') RETURNING id
                        """, new MapSqlParameterSource()
                        .addValue("uid", applicantId).addValue("ht", app.get("host_type"))
                        .addValue("bn", app.get("business_name")).addValue("bc", app.get("business_category")), UUID.class)
                    : existing.getFirst();
        }
        jdbc.update("UPDATE host_profiles SET verification_status = 'VERIFIED', updated_at = NOW() WHERE id = :hpid",
                Map.of("hpid", hostProfileId));

        // Create live charging station + device + port
        String stCode = "QC-PNQ-" + (500 + new Random().nextInt(499));
        String name = app.get("business_name") != null ? String.valueOf(app.get("business_name")) : app.get("applicant_name") + " Charging Point";
        String slug = name.toLowerCase().replaceAll("[^a-z0-9]+", "-") + "-" + stCode.toLowerCase();
        String locJson = String.valueOf(app.get("location_details"));
        double lat = 18.5904, lng = 73.7997;
        String area = "Pune", city = "Pune", pin = "411001", addr = "Verified Host Location, Pune";
        try {
            Map<String, Object> loc = new com.fasterxml.jackson.databind.ObjectMapper().readValue(locJson, Map.class);
            if (loc.get("latitude") instanceof Number n) lat = n.doubleValue();
            if (loc.get("longitude") instanceof Number n) lng = n.doubleValue();
            if (loc.get("city") != null) city = String.valueOf(loc.get("city"));
            if (loc.get("area") != null) area = String.valueOf(loc.get("area")); else area = city;
            if (loc.get("pinCode") != null) pin = String.valueOf(loc.get("pinCode"));
            if (loc.get("address") != null) addr = String.valueOf(loc.get("address"));
        } catch (Exception ignored) {}

        UUID stationId = jdbc.queryForObject("""
                INSERT INTO charging_stations (
                    station_code, host_profile_id, name, slug, description, station_type, status,
                    is_verified, is_open_24x7, address_line, area, city, district, state, pin_code,
                    location, approximate_location, corridor_tag, base_tariff_paise_per_kwh, primary_image_url, published_at
                ) VALUES (
                    :code, :hpid, :name, :slug, 'Newly verified QuickCharge host location.', 'COMMERCIAL', 'ACTIVE',
                    TRUE, TRUE, :addr, :area, :city, 'Pune', 'Maharashtra', :pin,
                    ST_SetSRID(ST_MakePoint(:lng, :lat), 4326), ST_SetSRID(ST_MakePoint(:lng, :lat), 4326),
                    'Pune Metro', 1450, '/assets/images/smart-wallbox.jpg', NOW()
                ) RETURNING id
                """, new MapSqlParameterSource()
                .addValue("code", stCode).addValue("hpid", hostProfileId).addValue("name", name)
                .addValue("slug", slug).addValue("addr", addr).addValue("area", area).addValue("city", city)
                .addValue("pin", pin).addValue("lng", lng).addValue("lat", lat), UUID.class);

        String devCode = "QC-DEV-" + (500 + new Random().nextInt(499));
        UUID devId = jdbc.queryForObject("""
                INSERT INTO charging_devices (device_code, station_id, manufacturer, model, serial_number, protocol, rated_power_w, online_status, is_simulated, last_heartbeat_at)
                VALUES (:dcode, :sid, 'QuickCharge Systems', 'QC-AC22 Smart', :sn, 'SIMULATED_MQTT', 22000, 'ONLINE', TRUE, NOW())
                RETURNING id
                """, new MapSqlParameterSource()
                .addValue("dcode", devCode).addValue("sid", stationId)
                .addValue("sn", "SN-" + devCode), UUID.class);

        jdbc.update("""
                INSERT INTO charging_ports (station_id, device_id, connector_type_id, port_number, port_label, current_type, max_power_w, status)
                SELECT :sid, :did, id, 1, 'Port A (Type 2)', 'AC', 22000, 'AVAILABLE' FROM connector_types WHERE code = 'TYPE_2_AC'
                """, Map.of("sid", stationId, "did", devId));

        jdbc.update("""
                UPDATE host_applications SET status = 'APPROVED', reviewed_by = :adm, reviewed_at = NOW(),
                    reviewer_notes = :rem, approved_station_id = :sid, host_profile_id = :hpid, updated_at = NOW()
                WHERE id = :id
                """, new MapSqlParameterSource()
                .addValue("adm", adminId).addValue("rem", req == null ? "Approved and published." : req.remarks())
                .addValue("sid", stationId).addValue("hpid", hostProfileId).addValue("id", id));

        jdbc.update("INSERT INTO host_application_history (application_id, from_status, to_status, changed_by, remarks) VALUES (:id, :from, 'APPROVED', :adm, :rem)",
                new MapSqlParameterSource().addValue("id", id).addValue("from", app.get("status"))
                        .addValue("adm", adminId).addValue("rem", "Station " + stCode + " activated."));

        auditService.log("HOST_APP_APPROVED", "administration", "HOST_APPLICATION", id.toString(),
                "Approved host application " + app.get("application_number") + " and created station " + stCode,
                Map.of("stationId", stationId, "deviceCode", devCode));

        return Map.of("success", true, "status", "APPROVED", "stationId", stationId, "stationCode", stCode, "deviceCode", devCode);
    }

    @PostMapping("/applications/{id}/reject")
    @Transactional
    public Map<String, Object> rejectApplication(@PathVariable UUID id, @RequestBody(required = false) DecisionRequest req) {
        UUID adminId = SecurityUtils.requireUserId();
        String remarks = req == null || req.remarks() == null ? "Does not meet verification requirements." : req.remarks();
        jdbc.update("""
                UPDATE host_applications SET status = 'REJECTED', reviewed_by = :adm, reviewed_at = NOW(),
                    rejection_reason = :rem, updated_at = NOW()
                WHERE id = :id
                """, new MapSqlParameterSource().addValue("adm", adminId).addValue("rem", remarks).addValue("id", id));
        auditService.log("HOST_APP_REJECTED", "administration", "HOST_APPLICATION", id.toString(), "Rejected host application: " + remarks, null);
        return Map.of("success", true, "status", "REJECTED");
    }

    @GetMapping("/devices")
    public List<Map<String, Object>> devices() {
        return jdbc.queryForList("""
                SELECT cd.*, s.name AS station_name, s.area AS station_area, s.city AS station_city,
                       (SELECT COUNT(*) FROM device_faults df WHERE df.device_id = cd.id AND df.status = 'OPEN') AS open_faults
                FROM charging_devices cd
                JOIN charging_stations s ON s.id = cd.station_id
                ORDER BY CASE cd.online_status WHEN 'FAULTED' THEN 1 WHEN 'OFFLINE' THEN 2 ELSE 3 END, cd.device_code
                """, Map.of());
    }

    @GetMapping("/transactions")
    public List<Map<String, Object>> transactions() {
        return jdbc.queryForList("""
                SELECT p.id, p.payment_reference, p.method, p.provider, p.gross_amount_paise,
                       p.platform_commission_paise, p.host_settlement_paise, p.status, p.paid_at,
                       u.full_name AS customer_name, s.name AS station_name, cs.session_reference,
                       cs.energy_consumed_wh, cs.initial_meter_wh, cs.final_meter_wh
                FROM payments p
                JOIN users u ON u.id = p.user_id
                LEFT JOIN charging_stations s ON s.id = p.station_id
                LEFT JOIN charging_sessions cs ON cs.id = p.session_id
                ORDER BY p.created_at DESC LIMIT 150
                """, Map.of());
    }

    @GetMapping("/transactions/export")
    public ResponseEntity<byte[]> exportTransactionsCsv() {
        List<Map<String, Object>> rows = transactions();
        StringBuilder sb = new StringBuilder("PaymentRef,Customer,Station,Energy_kWh,Gross_INR,Commission_INR,HostSettlement_INR,Method,Status\n");
        for (Map<String, Object> r : rows) {
            sb.append(r.get("payment_reference")).append(",")
              .append(csv(r.get("customer_name"))).append(",")
              .append(csv(r.get("station_name"))).append(",")
              .append(String.format("%.3f", r.get("energy_consumed_wh") == null ? 0 : ((Number) r.get("energy_consumed_wh")).doubleValue() / 1000.0)).append(",")
              .append(String.format("%.2f", ((Number) r.get("gross_amount_paise")).doubleValue() / 100.0)).append(",")
              .append(String.format("%.2f", ((Number) r.get("platform_commission_paise")).doubleValue() / 100.0)).append(",")
              .append(String.format("%.2f", ((Number) r.get("host_settlement_paise")).doubleValue() / 100.0)).append(",")
              .append(r.get("method")).append(",")
              .append(r.get("status")).append("\n");
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"quickcharge-transactions.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/settlements")
    public List<Map<String, Object>> settlements() {
        return jdbc.queryForList("""
                SELECT st.*, hp.business_name, u.full_name AS host_name
                FROM settlements st
                JOIN host_profiles hp ON hp.id = st.host_profile_id
                JOIN users u ON u.id = hp.user_id
                ORDER BY st.created_at DESC
                """, Map.of());
    }

    @PostMapping("/settlements/{id}/approve")
    @Transactional
    public Map<String, Object> approveSettlement(@PathVariable UUID id) {
        UUID adminId = SecurityUtils.requireUserId();
        Map<String, Object> st = jdbc.queryForMap("SELECT * FROM settlements WHERE id = :id", Map.of("id", id));
        String payoutRef = "MOCKUTR" + (100000 + new Random().nextInt(900000));
        jdbc.update("""
                UPDATE settlements SET status = 'PAID', payout_reference = :ref, approved_by = :adm, approved_at = NOW(), paid_at = NOW(), updated_at = NOW()
                WHERE id = :id
                """, new MapSqlParameterSource().addValue("ref", payoutRef).addValue("adm", adminId).addValue("id", id));
        jdbc.update("""
                UPDATE host_earnings SET status = 'SETTLED'
                WHERE id IN (SELECT host_earning_id FROM settlement_items WHERE settlement_id = :sid)
                """, Map.of("sid", id));
        jdbc.update("""
                UPDATE host_profiles SET pending_settlement_paise = GREATEST(0, pending_settlement_paise - :amt) WHERE id = :hpid
                """, new MapSqlParameterSource().addValue("amt", st.get("net_payout_paise")).addValue("hpid", st.get("host_profile_id")));
        auditService.log("SETTLEMENT_PAID", "settlements", "SETTLEMENT", id.toString(), "Approved and settled " + st.get("settlement_number"), Map.of("payoutRef", payoutRef));
        return Map.of("success", true, "status", "PAID", "payoutReference", payoutRef);
    }

    @GetMapping("/anomalies")
    public List<Map<String, Object>> anomalies() {
        return jdbc.queryForList("""
                SELECT aa.*, s.name AS station_name, cd.device_code
                FROM anomaly_alerts aa
                LEFT JOIN charging_stations s ON s.id = aa.station_id
                LEFT JOIN charging_devices cd ON cd.id = aa.device_id
                ORDER BY aa.detected_at DESC
                """, Map.of());
    }

    @PostMapping("/anomalies/{id}/review")
    public Map<String, Object> reviewAnomaly(@PathVariable UUID id, @RequestBody AnomalyReviewRequest req) {
        UUID adminId = SecurityUtils.requireUserId();
        jdbc.update("""
                UPDATE anomaly_alerts SET status = :st, reviewed_by = :adm, review_notes = :notes, resolved_at = NOW()
                WHERE id = :id
                """, new MapSqlParameterSource().addValue("st", req.status().toUpperCase()).addValue("adm", adminId).addValue("notes", req.reviewNotes()).addValue("id", id));
        return Map.of("success", true);
    }

    @GetMapping("/disputes")
    public List<Map<String, Object>> disputes() {
        return jdbc.queryForList("""
                SELECT d.*, u.full_name AS raised_by_name, s.name AS station_name
                FROM disputes d
                JOIN users u ON u.id = d.raised_by
                LEFT JOIN charging_stations s ON s.id = d.station_id
                ORDER BY d.created_at DESC
                """, Map.of());
    }

    @GetMapping("/tickets")
    public List<Map<String, Object>> tickets() {
        return jdbc.queryForList("""
                SELECT t.*, u.full_name AS user_name, u.email AS user_email, s.name AS station_name
                FROM support_tickets t
                JOIN users u ON u.id = t.user_id
                LEFT JOIN charging_stations s ON s.id = t.station_id
                ORDER BY t.created_at DESC
                """, Map.of());
    }

    @GetMapping("/audit-logs")
    public List<Map<String, Object>> auditLogs() {
        return jdbc.queryForList("""
                SELECT * FROM audit_logs ORDER BY created_at DESC LIMIT 150
                """, Map.of());
    }

    @GetMapping("/settings")
    public List<Map<String, Object>> settings() {
        return jdbc.queryForList("SELECT * FROM system_settings ORDER BY category, setting_key", Map.of());
    }

    @PutMapping("/settings/{key}")
    public Map<String, Object> updateSetting(@PathVariable String key, @RequestBody UpdateSettingRequest req) {
        jdbc.update("UPDATE system_settings SET setting_value = :val, updated_by = :uid, updated_at = NOW() WHERE setting_key = :key",
                new MapSqlParameterSource().addValue("val", req.value()).addValue("uid", SecurityUtils.requireUserId()).addValue("key", key));
        return Map.of("success", true, "key", key, "value", req.value());
    }

    private String csv(Object v) {
        if (v == null) return "";
        return "\"" + String.valueOf(v).replace("\"", "\"\"") + "\"";
    }
}
