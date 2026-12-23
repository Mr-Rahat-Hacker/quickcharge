package com.quickcharge.vehicles;

import com.quickcharge.common.ApiException;
import com.quickcharge.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.sql.Array;
import java.util.*;

@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {

    private final NamedParameterJdbcTemplate jdbc;

    public VehicleController(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record VehicleRequest(
            UUID modelId,
            @NotBlank String manufacturerName,
            @NotBlank String modelName,
            @NotBlank String category,
            @NotBlank String registrationNumber,
            @NotNull @Min(1000) Long batteryCapacityWh,
            @NotNull @Min(0) Integer maxAcPowerW,
            @NotNull @Min(0) Integer maxDcPowerW,
            String nickname,
            boolean isDefault,
            List<String> connectorCodes
    ) {}

    @GetMapping("/connectors")
    public List<Map<String, Object>> listConnectorTypes() {
        return jdbc.queryForList("""
                SELECT id, code, name, current_type, standard_spec, max_rated_power_kw, description
                FROM connector_types WHERE active = TRUE ORDER BY current_type, max_rated_power_kw DESC
                """, Map.of());
    }

    @GetMapping("/models")
    public List<Map<String, Object>> listVehicleModels(@RequestParam(required = false) String category) {
        String sql = """
                SELECT vm.id, m.name AS manufacturer_name, vm.name AS model_name, vm.category,
                       vm.battery_capacity_wh, vm.max_ac_power_w, vm.max_dc_power_w, vm.range_km,
                       vm.compatible_connector_codes
                FROM vehicle_models vm
                JOIN vehicle_manufacturers m ON m.id = vm.manufacturer_id
                WHERE vm.active = TRUE
                """ + (category != null && !category.isBlank() ? " AND vm.category = :cat " : "") +
                " ORDER BY m.name, vm.name";
        return jdbc.query(sql, category == null ? Map.of() : Map.of("cat", category), (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", rs.getObject("id"));
            m.put("manufacturerName", rs.getString("manufacturer_name"));
            m.put("modelName", rs.getString("model_name"));
            m.put("category", rs.getString("category"));
            m.put("batteryCapacityWh", rs.getLong("battery_capacity_wh"));
            m.put("maxAcPowerW", rs.getInt("max_ac_power_w"));
            m.put("maxDcPowerW", rs.getInt("max_dc_power_w"));
            m.put("rangeKm", rs.getObject("range_km"));
            Array arr = rs.getArray("compatible_connector_codes");
            m.put("compatibleConnectorCodes", arr == null ? List.of() : Arrays.asList((String[]) arr.getArray()));
            return m;
        });
    }

    @GetMapping
    public List<Map<String, Object>> listMyVehicles() {
        UUID userId = SecurityUtils.requireUserId();
        List<Map<String, Object>> list = jdbc.queryForList("""
                SELECT v.id, v.model_id, v.manufacturer_name, v.model_name, v.category,
                       v.registration_number, v.battery_capacity_wh, v.max_ac_power_w,
                       v.max_dc_power_w, v.nickname, v.is_default, v.created_at
                FROM vehicles v
                WHERE v.user_id = :uid AND v.active = TRUE
                ORDER BY v.is_default DESC, v.created_at DESC
                """, Map.of("uid", userId));

        for (Map<String, Object> v : list) {
            UUID vid = (UUID) v.get("id");
            List<Map<String, Object>> connectors = jdbc.queryForList("""
                    SELECT ct.id, ct.code, ct.name, ct.current_type
                    FROM vehicle_connectors vc
                    JOIN connector_types ct ON ct.id = vc.connector_type_id
                    WHERE vc.vehicle_id = :vid
                    """, Map.of("vid", vid));
            v.put("connectors", connectors);
        }
        return list;
    }

    @PostMapping
    @Transactional
    public Map<String, Object> addVehicle(@Valid @RequestBody VehicleRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        if (req.isDefault()) {
            jdbc.update("UPDATE vehicles SET is_default = FALSE WHERE user_id = :uid", Map.of("uid", userId));
        }
        UUID vid = jdbc.queryForObject("""
                INSERT INTO vehicles (user_id, model_id, manufacturer_name, model_name, category,
                    registration_number, battery_capacity_wh, max_ac_power_w, max_dc_power_w, nickname, is_default)
                VALUES (:uid, :modelId, :mfg, :model, :cat, :reg, :cap, :ac, :dc, :nick, :def)
                RETURNING id
                """, new MapSqlParameterSource()
                .addValue("uid", userId)
                .addValue("modelId", req.modelId())
                .addValue("mfg", req.manufacturerName().trim())
                .addValue("model", req.modelName().trim())
                .addValue("cat", req.category().trim().toUpperCase())
                .addValue("reg", req.registrationNumber().trim().toUpperCase())
                .addValue("cap", req.batteryCapacityWh())
                .addValue("ac", req.maxAcPowerW())
                .addValue("dc", req.maxDcPowerW())
                .addValue("nick", req.nickname())
                .addValue("def", req.isDefault()), UUID.class);

        syncConnectors(vid, req.connectorCodes());
        return Map.of("id", vid, "message", "Vehicle added successfully.");
    }

    @PutMapping("/{id}")
    @Transactional
    public Map<String, Object> updateVehicle(@PathVariable UUID id, @Valid @RequestBody VehicleRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        if (req.isDefault()) {
            jdbc.update("UPDATE vehicles SET is_default = FALSE WHERE user_id = :uid", Map.of("uid", userId));
        }
        int updated = jdbc.update("""
                UPDATE vehicles
                SET manufacturer_name = :mfg, model_name = :model, category = :cat,
                    registration_number = :reg, battery_capacity_wh = :cap,
                    max_ac_power_w = :ac, max_dc_power_w = :dc, nickname = :nick,
                    is_default = :def, updated_at = NOW()
                WHERE id = :id AND user_id = :uid
                """, new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("uid", userId)
                .addValue("mfg", req.manufacturerName().trim())
                .addValue("model", req.modelName().trim())
                .addValue("cat", req.category().trim().toUpperCase())
                .addValue("reg", req.registrationNumber().trim().toUpperCase())
                .addValue("cap", req.batteryCapacityWh())
                .addValue("ac", req.maxAcPowerW())
                .addValue("dc", req.maxDcPowerW())
                .addValue("nick", req.nickname())
                .addValue("def", req.isDefault()));
        if (updated == 0) {
            throw ApiException.notFound("Vehicle not found.");
        }
        if (req.connectorCodes() != null) {
            jdbc.update("DELETE FROM vehicle_connectors WHERE vehicle_id = :vid", Map.of("vid", id));
            syncConnectors(id, req.connectorCodes());
        }
        return Map.of("id", id, "message", "Vehicle updated successfully.");
    }

    @DeleteMapping("/{id}")
    @Transactional
    public Map<String, Object> deleteVehicle(@PathVariable UUID id) {
        UUID userId = SecurityUtils.requireUserId();
        int updated = jdbc.update("UPDATE vehicles SET active = FALSE, is_default = FALSE WHERE id = :id AND user_id = :uid",
                Map.of("id", id, "uid", userId));
        if (updated == 0) throw ApiException.notFound("Vehicle not found.");
        return Map.of("success", true, "message", "Vehicle removed.");
    }

    @PostMapping("/{id}/default")
    @Transactional
    public Map<String, Object> setDefault(@PathVariable UUID id) {
        UUID userId = SecurityUtils.requireUserId();
        jdbc.update("UPDATE vehicles SET is_default = FALSE WHERE user_id = :uid", Map.of("uid", userId));
        int updated = jdbc.update("UPDATE vehicles SET is_default = TRUE WHERE id = :id AND user_id = :uid AND active = TRUE",
                Map.of("id", id, "uid", userId));
        if (updated == 0) throw ApiException.notFound("Vehicle not found.");
        return Map.of("success", true);
    }

    private void syncConnectors(UUID vehicleId, List<String> codes) {
        if (codes == null || codes.isEmpty()) return;
        jdbc.update("""
                INSERT INTO vehicle_connectors (vehicle_id, connector_type_id)
                SELECT :vid, ct.id FROM connector_types ct WHERE ct.code IN (:codes)
                ON CONFLICT DO NOTHING
                """, new MapSqlParameterSource().addValue("vid", vehicleId).addValue("codes", codes));
    }
}
