package com.quickcharge.hosts;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quickcharge.audit.AuditService;
import com.quickcharge.common.ApiException;
import com.quickcharge.security.SecurityUtils;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

@RestController
@RequestMapping("/api/v1/hosts")
public class HostController {

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final AuditService auditService;
    private final MinioClient minioClient;

    @Value("${quickcharge.minio.bucket-documents:quickcharge-documents}")
    private String documentsBucket;

    @Value("${quickcharge.minio.enabled:true}")
    private boolean minioEnabled;

    public HostController(NamedParameterJdbcTemplate jdbc,
                          ObjectMapper objectMapper,
                          AuditService auditService,
                          MinioClient minioClient) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.auditService = auditService;
        this.minioClient = minioClient;
    }

    public record HostApplicationRequest(
            String onboardingType,
            String applicantName,
            String mobileNumber,
            String email,
            String hostType,
            String businessName,
            String businessCategory,
            Map<String, Object> propertyDetails,
            Map<String, Object> locationDetails,
            Map<String, Object> electricityDetails,
            Map<String, Object> equipmentDetails,
            Map<String, Object> businessConfig,
            Map<String, Object> settlementConfig,
            boolean declarationAccepted
    ) {}

    public record UpdateTariffRequest(long baseTariffPaisePerKwh, long parkingFeePaise, String reason) {}

    @PostMapping("/applications")
    @Transactional
    public Map<String, Object> submitApplication(@RequestBody HostApplicationRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        String appNumber = "QCAPP-2026-" + (1000 + new Random().nextInt(9000));
        String onboardingType = (req.onboardingType() == null || req.onboardingType().isBlank()) ? "EXISTING_EQUIPMENT" : req.onboardingType();
        String hostType = (req.hostType() == null || req.hostType().isBlank()) ? "INDIVIDUAL" : req.hostType();

        // Ensure host_profile exists so driver can seamlessly become host without new account
        List<UUID> hpIds = jdbc.queryForList("SELECT id FROM host_profiles WHERE user_id = :uid", Map.of("uid", userId), UUID.class);
        UUID hostProfileId;
        if (hpIds.isEmpty()) {
            hostProfileId = jdbc.queryForObject("""
                    INSERT INTO host_profiles (user_id, host_type, business_name, business_category, verification_status)
                    VALUES (:uid, :htype, :bname, :bcat, 'PENDING') RETURNING id
                    """, new MapSqlParameterSource()
                    .addValue("uid", userId).addValue("htype", hostType)
                    .addValue("bname", req.businessName() == null ? req.applicantName() : req.businessName())
                    .addValue("bcat", req.businessCategory() == null ? "INDIVIDUAL" : req.businessCategory()), UUID.class);
        } else {
            hostProfileId = hpIds.getFirst();
        }

        UUID appId = jdbc.queryForObject("""
                INSERT INTO host_applications (
                    application_number, applicant_user_id, host_profile_id, onboarding_type, status,
                    applicant_name, mobile_number, email, host_type, business_name, business_category,
                    property_details, location_details, electricity_details, equipment_details,
                    business_config, settlement_config, declaration_accepted, submitted_at
                ) VALUES (
                    :num, :uid, :hpid, :otype, 'SUBMITTED',
                    :name, :mob, :email, :htype, :bname, :bcat,
                    CAST(:prop AS jsonb), CAST(:loc AS jsonb), CAST(:elec AS jsonb), CAST(:equip AS jsonb),
                    CAST(:bcfg AS jsonb), CAST(:scfg AS jsonb), :decl, NOW()
                ) RETURNING id
                """, new MapSqlParameterSource()
                .addValue("num", appNumber).addValue("uid", userId).addValue("hpid", hostProfileId)
                .addValue("otype", onboardingType).addValue("name", req.applicantName())
                .addValue("mob", req.mobileNumber()).addValue("email", req.email())
                .addValue("htype", hostType).addValue("bname", req.businessName())
                .addValue("bcat", req.businessCategory() == null ? "INDIVIDUAL" : req.businessCategory())
                .addValue("prop", toJson(req.propertyDetails()))
                .addValue("loc", toJson(req.locationDetails()))
                .addValue("elec", toJson(req.electricityDetails()))
                .addValue("equip", toJson(req.equipmentDetails()))
                .addValue("bcfg", toJson(req.businessConfig()))
                .addValue("scfg", toJson(req.settlementConfig()))
                .addValue("decl", req.declarationAccepted()), UUID.class);

        jdbc.update("""
                INSERT INTO host_application_history (application_id, from_status, to_status, changed_by, remarks)
                VALUES (:aid, 'DRAFT', 'SUBMITTED', :uid, 'Submitted via 9-step Host Onboarding Wizard')
                """, new MapSqlParameterSource().addValue("aid", appId).addValue("uid", userId));

        auditService.log("HOST_APP_SUBMITTED", "hosts", "HOST_APPLICATION", appId.toString(),
                "Host application submitted: " + appNumber, Map.of("onboardingType", onboardingType));

        return Map.of("id", appId, "applicationNumber", appNumber, "status", "SUBMITTED");
    }

    @GetMapping("/applications/me")
    public List<Map<String, Object>> myApplications() {
        UUID userId = SecurityUtils.requireUserId();
        return jdbc.queryForList("""
                SELECT id, application_number, onboarding_type, status, applicant_name, business_name,
                       business_category, location_details, submitted_at, reviewed_at, reviewer_notes,
                       approved_station_id, created_at
                FROM host_applications WHERE applicant_user_id = :uid
                ORDER BY created_at DESC
                """, Map.of("uid", userId));
    }

    @PostMapping("/applications/{id}/documents")
    @Transactional
    public Map<String, Object> uploadDocument(@PathVariable UUID id,
                                              @RequestParam("documentType") String documentType,
                                              @RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) throw ApiException.badRequest("Uploaded file is empty.");
        String safeName = Optional.ofNullable(file.getOriginalFilename()).orElse("document.pdf").replaceAll("[^a-zA-Z0-9._-]", "_");
        String storageKey = "applications/" + id + "/" + UUID.randomUUID() + "-" + safeName;

        if (minioEnabled) {
            try {
                minioClient.putObject(PutObjectArgs.builder()
                        .bucket(documentsBucket)
                        .object(storageKey)
                        .stream(file.getInputStream(), file.getSize(), -1)
                        .contentType(Optional.ofNullable(file.getContentType()).orElse("application/octet-stream"))
                        .build());
            } catch (Exception e) {
                // Gracefully keep metadata in dev if MinIO unreachable
                storageKey = "local-fallback/" + storageKey;
            }
        }

        UUID docId = jdbc.queryForObject("""
                INSERT INTO host_documents (application_id, document_type, file_name, content_type, file_size_bytes, storage_bucket, storage_key)
                VALUES (:aid, :dtype, :fname, :ctype, :size, :bucket, :key)
                RETURNING id
                """, new MapSqlParameterSource()
                .addValue("aid", id)
                .addValue("dtype", documentType.toUpperCase())
                .addValue("fname", safeName)
                .addValue("ctype", Optional.ofNullable(file.getContentType()).orElse("application/octet-stream"))
                .addValue("size", file.getSize())
                .addValue("bucket", documentsBucket)
                .addValue("key", storageKey), UUID.class);

        return Map.of("id", docId, "fileName", safeName, "storageKey", storageKey, "status", "PENDING");
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        UUID userId = SecurityUtils.requireUserId();
        UUID hpid = resolveHostProfileId(userId);

        Map<String, Object> kpis = jdbc.queryForMap("""
                SELECT
                    COALESCE((SELECT SUM(net_earning_paise) FROM host_earnings WHERE host_profile_id = :hpid AND earned_at >= CURRENT_DATE), 0) AS today_revenue_paise,
                    COALESCE((SELECT SUM(net_earning_paise) FROM host_earnings WHERE host_profile_id = :hpid AND earned_at >= date_trunc('month', NOW())), 0) AS monthly_revenue_paise,
                    COALESCE((SELECT SUM(net_earning_paise) FROM host_earnings WHERE host_profile_id = :hpid), 0) AS total_revenue_paise,
                    COALESCE((SELECT COUNT(*) FROM charging_sessions WHERE host_profile_id = :hpid AND status = 'COMPLETED'), 0) AS total_sessions,
                    COALESCE((SELECT COUNT(*) FROM charging_sessions WHERE host_profile_id = :hpid AND status IN ('CHARGING','STARTING','SYNC_PENDING')), 0) AS active_sessions,
                    COALESCE((SELECT SUM(energy_consumed_wh) FROM charging_sessions WHERE host_profile_id = :hpid AND status = 'COMPLETED'), 0) AS total_energy_wh,
                    COALESCE((SELECT SUM(net_earning_paise) FROM host_earnings WHERE host_profile_id = :hpid AND status = 'PENDING_SETTLEMENT'), 0) AS pending_settlement_paise,
                    COALESCE((SELECT SUM(net_payout_paise) FROM settlements WHERE host_profile_id = :hpid AND status = 'PAID'), 0) AS successful_settlements_paise,
                    COALESCE((SELECT COUNT(*) FROM charging_stations WHERE host_profile_id = :hpid), 0) AS total_stations,
                    COALESCE((SELECT AVG(average_rating) FROM charging_stations WHERE host_profile_id = :hpid), 0) AS average_rating
                """, Map.of("hpid", hpid));

        List<Map<String, Object>> dailyEarnings = jdbc.queryForList("""
                SELECT to_char(date_trunc('day', earned_at), 'DD Mon') AS label,
                       COALESCE(SUM(net_earning_paise), 0) AS earnings_paise,
                       COALESCE(SUM(energy_consumed_wh), 0) AS energy_wh,
                       COUNT(*) AS sessions
                FROM host_earnings
                WHERE host_profile_id = :hpid
                GROUP BY date_trunc('day', earned_at)
                ORDER BY date_trunc('day', earned_at) ASC
                LIMIT 14
                """, Map.of("hpid", hpid));

        List<Map<String, Object>> stationPerf = jdbc.queryForList("""
                SELECT s.id, s.station_code, s.name, s.area, s.status, s.base_tariff_paise_per_kwh, s.average_rating,
                       COALESCE((SELECT COUNT(*) FROM charging_sessions cs WHERE cs.station_id = s.id AND cs.status = 'COMPLETED'), 0) AS sessions,
                       COALESCE((SELECT SUM(he.net_earning_paise) FROM host_earnings he WHERE he.station_id = s.id), 0) AS net_earnings_paise,
                       COALESCE((SELECT SUM(cs.energy_consumed_wh) FROM charging_sessions cs WHERE cs.station_id = s.id AND cs.status = 'COMPLETED'), 0) AS energy_wh
                FROM charging_stations s WHERE s.host_profile_id = :hpid
                ORDER BY net_earnings_paise DESC
                """, Map.of("hpid", hpid));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("hostProfileId", hpid);
        out.put("kpis", kpis);
        out.put("dailyEarnings", dailyEarnings);
        out.put("stationPerformance", stationPerf);
        return out;
    }

    @GetMapping("/stations")
    public List<Map<String, Object>> myStations() {
        UUID hpid = resolveHostProfileId(SecurityUtils.requireUserId());
        return jdbc.queryForList("""
                SELECT s.id, s.station_code, s.name, s.station_type, s.status, s.is_verified,
                       s.area, s.city, s.base_tariff_paise_per_kwh, s.parking_fee_paise, s.is_open_24x7,
                       s.has_solar, s.average_rating, s.primary_image_url,
                       (SELECT COUNT(*) FROM charging_ports cp WHERE cp.station_id = s.id) AS total_ports,
                       (SELECT COUNT(*) FROM charging_ports cp WHERE cp.station_id = s.id AND cp.status = 'AVAILABLE') AS available_ports,
                       (SELECT cd.online_status FROM charging_devices cd WHERE cd.station_id = s.id LIMIT 1) AS device_status
                FROM charging_stations s WHERE s.host_profile_id = :hpid
                ORDER BY s.created_at DESC
                """, Map.of("hpid", hpid));
    }

    @PutMapping("/stations/{id}/tariff")
    @Transactional
    public Map<String, Object> updateTariff(@PathVariable UUID id, @RequestBody UpdateTariffRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        UUID hpid = resolveHostProfileId(userId);
        List<Long> oldList = jdbc.queryForList(
                "SELECT base_tariff_paise_per_kwh FROM charging_stations WHERE id = :id AND host_profile_id = :hpid",
                Map.of("id", id, "hpid", hpid), Long.class);
        if (oldList.isEmpty()) throw ApiException.notFound("Station not found for this host.");
        if (req.baseTariffPaisePerKwh() < 500 || req.baseTariffPaisePerKwh() > 5000) {
            throw ApiException.badRequest("Permitted tariff must be between ₹5.00 and ₹50.00 per kWh.");
        }
        jdbc.update("""
                UPDATE charging_stations SET base_tariff_paise_per_kwh = :t, parking_fee_paise = :p, updated_at = NOW()
                WHERE id = :id
                """, new MapSqlParameterSource().addValue("t", req.baseTariffPaisePerKwh()).addValue("p", req.parkingFeePaise()).addValue("id", id));
        jdbc.update("""
                INSERT INTO tariff_history (station_id, old_price_paise_per_kwh, new_price_paise_per_kwh, changed_by, reason)
                VALUES (:sid, :old, :new, :uid, :reason)
                """, new MapSqlParameterSource()
                .addValue("sid", id).addValue("old", oldList.getFirst()).addValue("new", req.baseTariffPaisePerKwh())
                .addValue("uid", userId).addValue("reason", req.reason() == null ? "Updated by host" : req.reason()));
        auditService.log("TARIFF_UPDATED", "pricing", "STATION", id.toString(),
                "Tariff updated to ₹" + String.format("%.2f", req.baseTariffPaisePerKwh() / 100.0) + "/kWh", null);
        return Map.of("success", true, "newTariffPaisePerKwh", req.baseTariffPaisePerKwh());
    }

    @GetMapping("/earnings")
    public List<Map<String, Object>> earnings() {
        UUID hpid = resolveHostProfileId(SecurityUtils.requireUserId());
        return jdbc.queryForList("""
                SELECT he.*, s.name AS station_name, cs.session_reference, p.payment_reference
                FROM host_earnings he
                JOIN charging_stations s ON s.id = he.station_id
                JOIN charging_sessions cs ON cs.id = he.session_id
                JOIN payments p ON p.id = he.payment_id
                WHERE he.host_profile_id = :hpid
                ORDER BY he.earned_at DESC LIMIT 100
                """, Map.of("hpid", hpid));
    }

    @GetMapping("/settlements")
    public List<Map<String, Object>> settlements() {
        UUID hpid = resolveHostProfileId(SecurityUtils.requireUserId());
        return jdbc.queryForList("""
                SELECT * FROM settlements WHERE host_profile_id = :hpid ORDER BY created_at DESC
                """, Map.of("hpid", hpid));
    }

    @PostMapping("/settlements/request")
    @Transactional
    public Map<String, Object> requestSettlement() {
        UUID hpid = resolveHostProfileId(SecurityUtils.requireUserId());
        List<Map<String, Object>> pending = jdbc.queryForList(
                "SELECT id, gross_amount_paise, commission_paise, net_earning_paise FROM host_earnings WHERE host_profile_id = :hpid AND status = 'PENDING_SETTLEMENT'",
                Map.of("hpid", hpid));
        if (pending.isEmpty()) throw ApiException.badRequest("No pending earnings available for settlement.");

        long gross = pending.stream().mapToLong(r -> ((Number) r.get("gross_amount_paise")).longValue()).sum();
        long comm = pending.stream().mapToLong(r -> ((Number) r.get("commission_paise")).longValue()).sum();
        long net = pending.stream().mapToLong(r -> ((Number) r.get("net_earning_paise")).longValue()).sum();
        String snum = "QCSET-2026-" + (1000 + new Random().nextInt(9000));

        UUID sid = jdbc.queryForObject("""
                INSERT INTO settlements (settlement_number, host_profile_id, period_start, period_end,
                    gross_amount_paise, commission_paise, net_payout_paise, status, bank_reference_masked)
                VALUES (:num, :hpid, NOW() - INTERVAL '30 days', NOW(), :g, :c, :n, 'PENDING_APPROVAL',
                    COALESCE((SELECT masked_account_number FROM host_bank_references WHERE host_profile_id = :hpid LIMIT 1), 'UPI-VERIFIED'))
                RETURNING id
                """, new MapSqlParameterSource().addValue("num", snum).addValue("hpid", hpid)
                .addValue("g", gross).addValue("c", comm).addValue("n", net), UUID.class);

        for (Map<String, Object> row : pending) {
            jdbc.update("INSERT INTO settlement_items (settlement_id, host_earning_id, amount_paise) VALUES (:sid, :eid, :amt)",
                    new MapSqlParameterSource().addValue("sid", sid).addValue("eid", row.get("id")).addValue("amt", row.get("net_earning_paise")));
            jdbc.update("UPDATE host_earnings SET status = 'INCLUDED_IN_SETTLEMENT' WHERE id = :eid", Map.of("eid", row.get("id")));
        }
        return Map.of("id", sid, "settlementNumber", snum, "netPayoutPaise", net, "status", "PENDING_APPROVAL");
    }

    private UUID resolveHostProfileId(UUID userId) {
        List<UUID> ids = jdbc.queryForList("SELECT id FROM host_profiles WHERE user_id = :uid", Map.of("uid", userId), UUID.class);
        if (ids.isEmpty()) {
            return jdbc.queryForObject("""
                    INSERT INTO host_profiles (user_id, host_type, business_name, business_category, verification_status)
                    SELECT id, 'INDIVIDUAL', full_name, 'INDIVIDUAL', 'PENDING' FROM users WHERE id = :uid
                    RETURNING id
                    """, Map.of("uid", userId), UUID.class);
        }
        return ids.getFirst();
    }

    private String toJson(Object obj) {
        if (obj == null) return "{}";
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }
}
