package com.ginotoro.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import com.ginotoro.backend.config.ApplicationProperties;
import com.ginotoro.backend.repository.RefreshTokenSessionRepository;

import io.jsonwebtoken.JwtException;

@ExtendWith(MockitoExtension.class)
class JwtServiceTest {

    @Mock
    private RefreshTokenSessionRepository refreshTokenSessionRepository;

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        ApplicationProperties properties = new ApplicationProperties();
        ReflectionTestUtils.setField(properties, "accessExpiration", 900_000L);
        ReflectionTestUtils.setField(properties, "refreshExpiration", 604_800_000L);
        ReflectionTestUtils.setField(properties, "secretKeyBase64", Base64.getEncoder().encodeToString(
                "01234567890123456789012345678901".getBytes(StandardCharsets.UTF_8)));
        ReflectionTestUtils.setField(properties, "cookieSameSite", "Strict");
        ReflectionTestUtils.setField(properties, "cookieSecure", "true");
        jwtService = new JwtService(properties, refreshTokenSessionRepository);
    }

    @Test
    void accessTokenCannotBeUsedAsRefreshToken() {
        String accessToken = jwtService.generateAccessToken("user@example.com");

        assertEquals("user@example.com", jwtService.getAccessTokenEmail(accessToken));
        assertThrows(JwtException.class, () -> jwtService.consumeRefreshToken(accessToken));
    }

    @Test
    void refreshTokenCannotBeUsedAsAccessTokenAndCanOnlyBeConsumedOnce() {
        when(refreshTokenSessionRepository.deleteExpired(any(LocalDateTime.class))).thenReturn(0);
        when(refreshTokenSessionRepository.revokeIfActive(anyString(), any(LocalDateTime.class)))
                .thenReturn(1)
                .thenReturn(0);
        MockHttpServletResponse response = new MockHttpServletResponse();
        jwtService.setRefreshToken("user@example.com", response);
        String cookie = response.getHeader("Set-Cookie");
        String refreshToken = cookie.substring("refreshToken=".length(), cookie.indexOf(';'));

        assertThrows(JwtException.class, () -> jwtService.getAccessTokenEmail(refreshToken));
        assertEquals("user@example.com", jwtService.consumeRefreshToken(refreshToken));
        assertThrows(JwtException.class, () -> jwtService.consumeRefreshToken(refreshToken));
    }
}
