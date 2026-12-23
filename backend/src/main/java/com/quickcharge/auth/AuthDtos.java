package com.quickcharge.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AuthDtos {

    public record RegisterRequest(
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 20) String mobileNumber,
            @NotBlank @Size(min = 8, max = 100) String password,
            boolean applyAsHost
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank @Email String email
    ) {}

    public record ResetPasswordRequest(
            @NotBlank String token,
            @NotBlank @Size(min = 8, max = 100) String newPassword
    ) {}

    public record UpdateProfileRequest(
            @NotBlank @Size(min = 2, max = 150) String fullName,
            String mobileNumber,
            String preferredLanguage
    ) {}

    public record UserResponse(
            UUID id,
            String email,
            String mobileNumber,
            String fullName,
            String status,
            boolean emailVerified,
            boolean mobileVerified,
            String preferredLanguage,
            List<String> roles,
            List<String> permissions,
            UUID hostProfileId,
            Instant lastLoginAt,
            Instant createdAt
    ) {}

    public record AuthResponse(
            String accessToken,
            long expiresInSeconds,
            UserResponse user
    ) {}
}
