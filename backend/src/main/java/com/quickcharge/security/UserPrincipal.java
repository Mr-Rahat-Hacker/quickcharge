package com.quickcharge.security;

import java.util.List;
import java.util.UUID;

public record UserPrincipal(
        UUID userId,
        String email,
        String fullName,
        List<String> roles,
        List<String> permissions
) {
    public boolean hasRole(String roleCode) {
        return roles != null && roles.contains(roleCode);
    }

    public boolean isAdmin() {
        return hasRole("SUPER_ADMIN") || hasRole("ADMIN");
    }
}
