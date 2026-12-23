package com.quickcharge.auth;

import com.quickcharge.audit.AuditService;
import com.quickcharge.common.ApiException;
import com.quickcharge.security.JwtService;
import com.quickcharge.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;

    public AuthService(NamedParameterJdbcTemplate jdbc,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AuditService auditService) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
    }

    public record AuthResult(AuthDtos.AuthResponse response, String rawRefreshToken) {}

    @Transactional
    public AuthResult register(AuthDtos.RegisterRequest req, String ip, String userAgent) {
        String email = req.email().trim().toLowerCase();
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE LOWER(email) = :email",
                Map.of("email", email), Integer.class);
        if (exists != null && exists > 0) {
            throw ApiException.conflict("EMAIL_EXISTS", "An account with this email already exists.");
        }
        String mobile = req.mobileNumber().trim();
        Integer mobileExists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE mobile_number = :mobile",
                Map.of("mobile", mobile), Integer.class);
        if (mobileExists != null && mobileExists > 0) {
            throw ApiException.conflict("MOBILE_EXISTS", "An account with this mobile number already exists.");
        }

        UUID userId = jdbc.queryForObject("""
                INSERT INTO users (email, mobile_number, password_hash, full_name, status, email_verified, mobile_verified)
                VALUES (:email, :mobile, :hash, :name, 'ACTIVE', FALSE, FALSE)
                RETURNING id
                """,
                new MapSqlParameterSource()
                        .addValue("email", email)
                        .addValue("mobile", mobile)
                        .addValue("hash", passwordEncoder.encode(req.password()))
                        .addValue("name", req.fullName().trim()),
                UUID.class);

        assignRole(userId, "EV_DRIVER");
        if (req.applyAsHost()) {
            assignRole(userId, "CHARGING_HOST");
            jdbc.update("""
                    INSERT INTO host_profiles (user_id, host_type, business_name, business_category, verification_status)
                    VALUES (:uid, 'INDIVIDUAL', :bname, 'INDIVIDUAL', 'PENDING')
                    ON CONFLICT (user_id) DO NOTHING
                    """, new MapSqlParameterSource().addValue("uid", userId).addValue("bname", req.fullName().trim()));
        }

        jdbc.update("INSERT INTO driver_profiles (user_id) VALUES (:uid) ON CONFLICT (user_id) DO NOTHING",
                Map.of("uid", userId));
        jdbc.update("INSERT INTO notification_preferences (user_id) VALUES (:uid) ON CONFLICT (user_id) DO NOTHING",
                Map.of("uid", userId));
        jdbc.update("""
                INSERT INTO notifications (user_id, title, message, type, channel)
                VALUES (:uid, 'Welcome to QuickCharge', 'Your account is ready. Add your EV to discover compatible charging stations in Pune.', 'SYSTEM', 'IN_APP')
                """, Map.of("uid", userId));

        auditService.logWithActor(userId, email, "EV_DRIVER", "USER_REGISTERED", "auth", "USER", userId.toString(),
                "New user registered: " + email, Map.of("applyAsHost", req.applyAsHost()));

        return issueTokens(userId, UUID.randomUUID(), ip, userAgent);
    }

    @Transactional
    public AuthResult login(AuthDtos.LoginRequest req, String ip, String userAgent) {
        String email = req.email().trim().toLowerCase();
        Map<String, Object> row;
        try {
            row = jdbc.queryForMap("""
                    SELECT id, email, password_hash, full_name, status
                    FROM users WHERE LOWER(email) = :email
                    """, Map.of("email", email));
        } catch (EmptyResultDataAccessException e) {
            recordLoginHistory(null, email, false, "USER_NOT_FOUND", ip, userAgent);
            throw ApiException.unauthorized("Invalid email or password.");
        }

        UUID userId = (UUID) row.get("id");
        String status = (String) row.get("status");
        String hash = (String) row.get("password_hash");

        if (!passwordEncoder.matches(req.password(), hash)) {
            jdbc.update("UPDATE users SET failed_login_attempts = failed_login_attempts + 1 WHERE id = :id",
                    Map.of("id", userId));
            recordLoginHistory(userId, email, false, "INVALID_PASSWORD", ip, userAgent);
            throw ApiException.unauthorized("Invalid email or password.");
        }

        if ("SUSPENDED".equals(status) || "DEACTIVATED".equals(status)) {
            recordLoginHistory(userId, email, false, "ACCOUNT_" + status, ip, userAgent);
            throw ApiException.forbidden("Your account is " + status.toLowerCase() + ". Please contact support.");
        }

        jdbc.update("UPDATE users SET failed_login_attempts = 0, last_login_at = NOW() WHERE id = :id",
                Map.of("id", userId));
        recordLoginHistory(userId, email, true, null, ip, userAgent);

        return issueTokens(userId, UUID.randomUUID(), ip, userAgent);
    }

    @Transactional
    public AuthResult refresh(String rawRefreshToken, String ip, String userAgent) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw ApiException.unauthorized("Refresh token is missing.");
        }
        String hash = jwtService.hashToken(rawRefreshToken);
        Map<String, Object> tokenRow;
        try {
            tokenRow = jdbc.queryForMap("""
                    SELECT id, user_id, family_id, expires_at, revoked_at
                    FROM refresh_tokens WHERE token_hash = :hash
                    """, Map.of("hash", hash));
        } catch (EmptyResultDataAccessException e) {
            throw ApiException.unauthorized("Invalid refresh token.");
        }

        UUID tokenId = (UUID) tokenRow.get("id");
        UUID userId = (UUID) tokenRow.get("user_id");
        UUID familyId = (UUID) tokenRow.get("family_id");
        Instant expiresAt = ((Timestamp) tokenRow.get("expires_at")).toInstant();
        Timestamp revokedAt = (Timestamp) tokenRow.get("revoked_at");

        // Token reuse detection: revoke the entire family
        if (revokedAt != null) {
            jdbc.update("UPDATE refresh_tokens SET revoked_at = NOW() WHERE family_id = :fid AND revoked_at IS NULL",
                    Map.of("fid", familyId));
            throw ApiException.unauthorized("Refresh token has already been rotated. Please log in again.");
        }
        if (expiresAt.isBefore(Instant.now())) {
            throw ApiException.unauthorized("Refresh token expired. Please log in again.");
        }

        AuthResult next = issueTokens(userId, familyId, ip, userAgent);
        String nextHash = jwtService.hashToken(next.rawRefreshToken());
        UUID nextId = jdbc.queryForObject(
                "SELECT id FROM refresh_tokens WHERE token_hash = :hash",
                Map.of("hash", nextHash), UUID.class);
        jdbc.update("UPDATE refresh_tokens SET revoked_at = NOW(), replaced_by_token_id = :nextId WHERE id = :id",
                new MapSqlParameterSource().addValue("nextId", nextId).addValue("id", tokenId));
        return next;
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String hash = jwtService.hashToken(rawRefreshToken);
            jdbc.update("UPDATE refresh_tokens SET revoked_at = NOW() WHERE token_hash = :hash AND revoked_at IS NULL",
                    Map.of("hash", hash));
        }
    }

    @Transactional
    public String requestPasswordReset(String emailInput) {
        String email = emailInput.trim().toLowerCase();
        List<UUID> ids = jdbc.queryForList("SELECT id FROM users WHERE LOWER(email) = :email",
                Map.of("email", email), UUID.class);
        if (ids.isEmpty()) {
            return null;
        }
        String rawToken = UUID.randomUUID().toString();
        jdbc.update("""
                UPDATE users
                SET password_reset_token_hash = :hash, password_reset_expires_at = NOW() + INTERVAL '30 minutes'
                WHERE id = :id
                """, new MapSqlParameterSource().addValue("hash", jwtService.hashToken(rawToken)).addValue("id", ids.getFirst()));
        log.info("[MOCK EMAIL] Password reset token generated for {} (expires in 30 min)", email);
        return rawToken;
    }

    @Transactional
    public void resetPassword(AuthDtos.ResetPasswordRequest req) {
        String hash = jwtService.hashToken(req.token());
        int updated = jdbc.update("""
                UPDATE users
                SET password_hash = :pwd, password_reset_token_hash = NULL, password_reset_expires_at = NULL
                WHERE password_reset_token_hash = :hash AND password_reset_expires_at > NOW()
                """, new MapSqlParameterSource().addValue("pwd", passwordEncoder.encode(req.newPassword())).addValue("hash", hash));
        if (updated == 0) {
            throw ApiException.badRequest("Invalid or expired password reset token.");
        }
    }

    public AuthDtos.UserResponse getUserResponse(UUID userId) {
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT u.id, u.email, u.mobile_number, u.full_name, u.status,
                       u.email_verified, u.mobile_verified, u.preferred_language,
                       u.last_login_at, u.created_at,
                       hp.id AS host_profile_id
                FROM users u
                LEFT JOIN host_profiles hp ON hp.user_id = u.id
                WHERE u.id = :uid
                """, Map.of("uid", userId));

        List<String> roles = jdbc.queryForList("""
                SELECT r.code FROM roles r
                JOIN user_roles ur ON ur.role_id = r.id
                WHERE ur.user_id = :uid ORDER BY r.code
                """, Map.of("uid", userId), String.class);

        List<String> permissions = jdbc.queryForList("""
                SELECT DISTINCT p.code FROM permissions p
                JOIN role_permissions rp ON rp.permission_id = p.id
                JOIN user_roles ur ON ur.role_id = rp.role_id
                WHERE ur.user_id = :uid ORDER BY p.code
                """, Map.of("uid", userId), String.class);

        Timestamp lastLogin = (Timestamp) row.get("last_login_at");
        Timestamp created = (Timestamp) row.get("created_at");

        return new AuthDtos.UserResponse(
                (UUID) row.get("id"),
                (String) row.get("email"),
                (String) row.get("mobile_number"),
                (String) row.get("full_name"),
                (String) row.get("status"),
                Boolean.TRUE.equals(row.get("email_verified")),
                Boolean.TRUE.equals(row.get("mobile_verified")),
                (String) row.get("preferred_language"),
                roles,
                permissions,
                (UUID) row.get("host_profile_id"),
                lastLogin == null ? null : lastLogin.toInstant(),
                created == null ? null : created.toInstant()
        );
    }

    @Transactional
    public AuthDtos.UserResponse updateProfile(UUID userId, AuthDtos.UpdateProfileRequest req) {
        jdbc.update("""
                UPDATE users
                SET full_name = :name,
                    mobile_number = COALESCE(:mobile, mobile_number),
                    preferred_language = COALESCE(:lang, preferred_language),
                    updated_at = NOW()
                WHERE id = :uid
                """, new MapSqlParameterSource()
                .addValue("name", req.fullName().trim())
                .addValue("mobile", req.mobileNumber() == null || req.mobileNumber().isBlank() ? null : req.mobileNumber().trim())
                .addValue("lang", req.preferredLanguage())
                .addValue("uid", userId));
        return getUserResponse(userId);
    }

    public List<Map<String, Object>> getLoginHistory(UUID userId) {
        return jdbc.queryForList("""
                SELECT id, email_attempted, success, failure_reason, ip_address, created_at
                FROM login_history WHERE user_id = :uid ORDER BY created_at DESC LIMIT 25
                """, Map.of("uid", userId));
    }

    public void assignRole(UUID userId, String roleCode) {
        jdbc.update("""
                INSERT INTO user_roles (user_id, role_id)
                SELECT :uid, r.id FROM roles r WHERE r.code = :code
                ON CONFLICT DO NOTHING
                """, new MapSqlParameterSource().addValue("uid", userId).addValue("code", roleCode));
    }

    private AuthResult issueTokens(UUID userId, UUID familyId, String ip, String userAgent) {
        AuthDtos.UserResponse user = getUserResponse(userId);
        UserPrincipal principal = new UserPrincipal(user.id(), user.email(), user.fullName(), user.roles(), user.permissions());
        String accessToken = jwtService.generateAccessToken(principal);
        String rawRefresh = UUID.randomUUID() + "." + UUID.randomUUID();
        Instant refreshExpiry = Instant.now().plusMillis(jwtService.getRefreshExpirationMs());

        jdbc.update("""
                INSERT INTO refresh_tokens (user_id, family_id, token_hash, expires_at, ip_address, user_agent)
                VALUES (:uid, :fid, :hash, :exp, :ip, :ua)
                """, new MapSqlParameterSource()
                .addValue("uid", userId)
                .addValue("fid", familyId)
                .addValue("hash", jwtService.hashToken(rawRefresh))
                .addValue("exp", Timestamp.from(refreshExpiry))
                .addValue("ip", ip)
                .addValue("ua", userAgent));

        return new AuthResult(
                new AuthDtos.AuthResponse(accessToken, jwtService.getAccessExpirationMs() / 1000, user),
                rawRefresh
        );
    }

    private void recordLoginHistory(UUID userId, String email, boolean success, String reason, String ip, String ua) {
        jdbc.update("""
                INSERT INTO login_history (user_id, email_attempted, success, failure_reason, ip_address, user_agent)
                VALUES (:uid, :email, :success, :reason, :ip, :ua)
                """, new MapSqlParameterSource()
                .addValue("uid", userId)
                .addValue("email", email)
                .addValue("success", success)
                .addValue("reason", reason)
                .addValue("ip", ip)
                .addValue("ua", ua));
    }
}
