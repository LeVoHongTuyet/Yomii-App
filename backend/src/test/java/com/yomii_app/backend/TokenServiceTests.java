package com.yomii_app.backend;

import com.yomii_app.backend.api.TokenService;
import com.yomii_app.backend.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.JwtException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TokenServiceTests {
    @Test
    void tokenSurvivesServiceRestartWithSameSecret() {
        String secret = UUID.randomUUID().toString();
        var user = new User();
        user.setId("reader-1");
        String token = new TokenService(null, secret).issue(user).token();

        assertEquals(user.getId(), new TokenService(null, secret).decoder().decode(token).getSubject());
        var rotated = new TokenService(null, UUID.randomUUID().toString());
        assertThrows(JwtException.class, () -> rotated.decoder().decode(token));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "short", "                                "})
    void rejectsMissingOrInvalidSecret(String secret) {
        var error = assertThrows(IllegalStateException.class, () -> new TokenService(null, secret));
        assertTrue(error.getMessage().contains("APP_JWT_SECRET"));
    }
}
