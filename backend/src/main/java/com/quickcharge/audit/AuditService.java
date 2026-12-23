package com.quickcharge.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quickcharge.security.SecurityUtils;
import com.quickcharge.security.UserPrincipal;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class AuditService {

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AuditService(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public void log(String action, String module, String entityType, String entityId, String summary, Object newValues) {
        Optional<UserPrincipal> actor = SecurityUtils.currentPrincipal();
        logWithActor(
                actor.map(UserPrincipal::userId).orElse(null),
                actor.map(UserPrincipal::email).orElse("system"),
                actor.map(a -> String.join(",", a.roles())).orElse("SYSTEM"),
                action, module, entityType, entityId, summary, newValues
        );
    }

    public void logWithActor(UUID actorId, String actorEmail, String actorRole,
                             String action, String module, String entityType,
                             String entityId, String summary, Object newValues) {
        String json = null;
        if (newValues != null) {
            try {
                json = objectMapper.writeValueAsString(newValues);
            } catch (Exception ignored) {
                json = null;
            }
        }
        jdbc.update("""
                INSERT INTO audit_logs (actor_user_id, actor_email, actor_role, action, module, entity_type, entity_id, summary, new_values)
                VALUES (:actorId, :email, :role, :action, :module, :entityType, :entityId, :summary, CAST(:newValues AS jsonb))
                """,
                new MapSqlParameterSource()
                        .addValue("actorId", actorId)
                        .addValue("email", actorEmail)
                        .addValue("role", actorRole)
                        .addValue("action", action)
                        .addValue("module", module)
                        .addValue("entityType", entityType)
                        .addValue("entityId", entityId)
                        .addValue("summary", summary)
                        .addValue("newValues", json)
        );
    }
}
