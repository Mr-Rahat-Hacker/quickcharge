package com.quickcharge.verification;

import com.quickcharge.audit.AuditService;
import com.quickcharge.common.ApiException;
import com.quickcharge.security.SecurityUtils;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/field")
public class VerificationController {

    private final NamedParameterJdbcTemplate jdbc;
    private final AuditService auditService;

    public VerificationController(NamedParameterJdbcTemplate jdbc, AuditService auditService) {
        this.jdbc = jdbc;
        this.auditService = auditService;
    }

    public record CompleteInspectionRequest(
            double latitude,
            double longitude,
            boolean gpsConfirmed,
            boolean parkingAccessible,
            String equipmentSerialVerified,
            boolean earthingChecked,
            String mcbRatingVerified,
            boolean electricalSafetyOk,
            String recommendation,
            String remarks
    ) {}

    @GetMapping("/inspections")
    public List<Map<String, Object>> listInspections() {
        return jdbc.queryForList("""
                SELECT vr.id, vr.request_number, vr.request_type, vr.priority, vr.status, vr.scheduled_at, vr.notes,
                       ha.id AS application_id, ha.application_number, ha.applicant_name, ha.mobile_number,
                       ha.business_name, ha.business_category, ha.location_details, ha.electricity_details,
                       ha.equipment_details, ha.status AS application_status,
                       u.full_name AS assignee_name
                FROM verification_requests vr
                JOIN host_applications ha ON ha.id = vr.application_id
                LEFT JOIN verification_assignments va ON va.verification_request_id = vr.id
                LEFT JOIN users u ON u.id = va.assignee_user_id
                ORDER BY CASE vr.priority WHEN 'URGENT' THEN 1 WHEN 'HIGH' THEN 2 WHEN 'NORMAL' THEN 3 ELSE 4 END,
                         vr.created_at DESC
                """, Map.of());
    }

    @PostMapping("/inspections/{requestId}/complete")
    @Transactional
    public Map<String, Object> completeInspection(@PathVariable UUID requestId,
                                                  @RequestBody CompleteInspectionRequest req) {
        UUID inspectorId = SecurityUtils.requireUserId();
        Map<String, Object> vr = jdbc.queryForMap("SELECT * FROM verification_requests WHERE id = :id", Map.of("id", requestId));
        UUID appId = (UUID) vr.get("application_id");

        String rec = req.recommendation() == null ? "APPROVE" : req.recommendation().toUpperCase();
        if (!List.of("APPROVE", "REJECT", "REINSPECTION_REQUIRED", "INSTALLATION_REQUIRED").contains(rec)) {
            throw ApiException.badRequest("Invalid recommendation value.");
        }

        UUID fiId = jdbc.queryForObject("""
                INSERT INTO field_inspections (
                    verification_request_id, inspector_user_id, application_id,
                    gps_location, gps_confirmed, parking_accessible, equipment_serial_verified,
                    earthing_checked, mcb_rating_verified, electrical_safety_ok,
                    recommendation, remarks, inspected_at
                ) VALUES (
                    :vrid, :uid, :aid,
                    ST_SetSRID(ST_MakePoint(:lng, :lat), 4326), :gps, :park, :serial,
                    :earth, :mcb, :safe, :rec, :rem, NOW()
                ) RETURNING id
                """, new MapSqlParameterSource()
                .addValue("vrid", requestId).addValue("uid", inspectorId).addValue("aid", appId)
                .addValue("lng", req.longitude()).addValue("lat", req.latitude())
                .addValue("gps", req.gpsConfirmed()).addValue("park", req.parkingAccessible())
                .addValue("serial", req.equipmentSerialVerified()).addValue("earth", req.earthingChecked())
                .addValue("mcb", req.mcbRatingVerified()).addValue("safe", req.electricalSafetyOk())
                .addValue("rec", rec).addValue("rem", req.remarks()), UUID.class);

        String reportNo = "QCIR-2026-" + (1000 + new Random().nextInt(9000));
        jdbc.update("""
                INSERT INTO inspection_reports (field_inspection_id, report_number, summary, recommendation)
                VALUES (:fi, :rno, :sum, :rec)
                """, new MapSqlParameterSource()
                .addValue("fi", fiId).addValue("rno", reportNo)
                .addValue("sum", "On-site check completed. Earthing=" + req.earthingChecked() + ", MCB=" + req.mcbRatingVerified() + ", GPS=" + req.gpsConfirmed() + ". " + Optional.ofNullable(req.remarks()).orElse(""))
                .addValue("rec", rec));

        jdbc.update("UPDATE verification_requests SET status = 'COMPLETED', updated_at = NOW() WHERE id = :id", Map.of("id", requestId));
        jdbc.update("UPDATE verification_assignments SET status = 'COMPLETED', completed_at = NOW() WHERE verification_request_id = :id", Map.of("id", requestId));

        String nextAppStatus = switch (rec) {
            case "APPROVE" -> "TECHNICAL_INSPECTION_PENDING";
            case "INSTALLATION_REQUIRED" -> "INSTALLATION_PENDING";
            case "REINSPECTION_REQUIRED" -> "ADDITIONAL_INFORMATION_REQUIRED";
            default -> "REJECTED";
        };
        jdbc.update("UPDATE host_applications SET status = :st, updated_at = NOW() WHERE id = :aid",
                new MapSqlParameterSource().addValue("st", nextAppStatus).addValue("aid", appId));
        jdbc.update("INSERT INTO host_application_history (application_id, from_status, to_status, changed_by, remarks) VALUES (:aid, 'FIELD_VERIFICATION_PENDING', :st, :uid, :rem)",
                new MapSqlParameterSource().addValue("aid", appId).addValue("st", nextAppStatus).addValue("uid", inspectorId).addValue("rem", "Field report " + reportNo + ": " + rec));

        auditService.log("INSPECTION_COMPLETED", "verification", "FIELD_INSPECTION", fiId.toString(),
                "Completed inspection " + reportNo + " with recommendation " + rec, Map.of("applicationId", appId));

        return Map.of("inspectionId", fiId, "reportNumber", reportNo, "recommendation", rec, "nextApplicationStatus", nextAppStatus);
    }

    @GetMapping("/reports")
    public List<Map<String, Object>> listReports() {
        return jdbc.queryForList("""
                SELECT ir.*, fi.gps_confirmed, fi.parking_accessible, fi.earthing_checked, fi.electrical_safety_ok,
                       fi.mcb_rating_verified, fi.equipment_serial_verified, fi.remarks, fi.inspected_at,
                       ha.application_number, ha.applicant_name, ha.business_name,
                       u.full_name AS inspector_name
                FROM inspection_reports ir
                JOIN field_inspections fi ON fi.id = ir.field_inspection_id
                JOIN host_applications ha ON ha.id = fi.application_id
                JOIN users u ON u.id = fi.inspector_user_id
                ORDER BY ir.generated_at DESC LIMIT 50
                """, Map.of());
    }
}
