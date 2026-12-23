package com.quickcharge.security;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    @Test
    void generatesAndParsesValidAccessToken() {
        JwtService jwt = new JwtService("test-signing-key-must-be-at-least-32-bytes-long-quickcharge", 60_000L, 600_000L);
        UUID uid = UUID.randomUUID();
        UserPrincipal original = new UserPrincipal(uid, "driver@quickcharge.in", "Aarav Kulkarni",
                List.of("EV_DRIVER"), List.of("STATION_VIEW", "BOOKING_CREATE"));

        String token = jwt.generateAccessToken(original);
        assertNotNull(token);

        UserPrincipal parsed = jwt.parseAccessToken(token);
        assertEquals(uid, parsed.userId());
        assertEquals("driver@quickcharge.in", parsed.email());
        assertTrue(parsed.hasRole("EV_DRIVER"));
        assertFalse(parsed.isAdmin());
    }

    @Test
    void hashesRefreshTokensDeterministically() {
        JwtService jwt = new JwtService("test-signing-key-must-be-at-least-32-bytes-long-quickcharge", 60_000L, 600_000L);
        String h1 = jwt.hashToken("sample-refresh-token-123");
        String h2 = jwt.hashToken("sample-refresh-token-123");
        assertEquals(h1, h2);
        assertNotEquals("sample-refresh-token-123", h1);
        assertEquals(64, h1.length());
    }
}
