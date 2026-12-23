package com.quickcharge.auth;

import com.quickcharge.security.SecurityUtils;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String REFRESH_COOKIE = "qc_refresh_token";

    private final AuthService authService;

    @Value("${quickcharge.cookie.secure:false}")
    private boolean cookieSecure;

    @Value("${quickcharge.jwt.refresh-expiration-ms:604800000}")
    private long refreshExpirationMs;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthDtos.AuthResponse> register(@Valid @RequestBody AuthDtos.RegisterRequest req,
                                                          HttpServletRequest request,
                                                          HttpServletResponse response) {
        AuthService.AuthResult result = authService.register(req, request.getRemoteAddr(), request.getHeader("User-Agent"));
        setRefreshCookie(response, result.rawRefreshToken(), refreshExpirationMs / 1000);
        return ResponseEntity.status(HttpStatus.CREATED).body(result.response());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthDtos.AuthResponse> login(@Valid @RequestBody AuthDtos.LoginRequest req,
                                                       HttpServletRequest request,
                                                       HttpServletResponse response) {
        AuthService.AuthResult result = authService.login(req, request.getRemoteAddr(), request.getHeader("User-Agent"));
        setRefreshCookie(response, result.rawRefreshToken(), refreshExpirationMs / 1000);
        return ResponseEntity.ok(result.response());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthDtos.AuthResponse> refresh(HttpServletRequest request, HttpServletResponse response) {
        String raw = extractRefreshCookie(request);
        AuthService.AuthResult result = authService.refresh(raw, request.getRemoteAddr(), request.getHeader("User-Agent"));
        setRefreshCookie(response, result.rawRefreshToken(), refreshExpirationMs / 1000);
        return ResponseEntity.ok(result.response());
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletRequest request, HttpServletResponse response) {
        authService.logout(extractRefreshCookie(request));
        setRefreshCookie(response, "", 0);
        return ResponseEntity.ok(Map.of("success", true, "message", "Logged out successfully."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, Object>> forgotPassword(@Valid @RequestBody AuthDtos.ForgotPasswordRequest req) {
        authService.requestPasswordReset(req.email());
        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "If an account exists for this email, a password reset instruction has been queued (mock mail mode)."
        ));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, Object>> resetPassword(@Valid @RequestBody AuthDtos.ResetPasswordRequest req) {
        authService.resetPassword(req);
        return ResponseEntity.ok(Map.of("success", true, "message", "Password updated successfully."));
    }

    @GetMapping("/me")
    public ResponseEntity<AuthDtos.UserResponse> me() {
        return ResponseEntity.ok(authService.getUserResponse(SecurityUtils.requireUserId()));
    }

    @PutMapping("/me")
    public ResponseEntity<AuthDtos.UserResponse> updateMe(@Valid @RequestBody AuthDtos.UpdateProfileRequest req) {
        return ResponseEntity.ok(authService.updateProfile(SecurityUtils.requireUserId(), req));
    }

    @GetMapping("/login-history")
    public ResponseEntity<List<Map<String, Object>>> loginHistory() {
        return ResponseEntity.ok(authService.getLoginHistory(SecurityUtils.requireUserId()));
    }

    private void setRefreshCookie(HttpServletResponse response, String value, long maxAgeSeconds) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(Duration.ofSeconds(maxAgeSeconds))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String extractRefreshCookie(HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        return Arrays.stream(request.getCookies())
                .filter(c -> REFRESH_COOKIE.equals(c.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }
}
