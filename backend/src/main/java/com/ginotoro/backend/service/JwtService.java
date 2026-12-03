package com.ginotoro.backend.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.HexFormat;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ginotoro.backend.config.ApplicationProperties;
import com.ginotoro.backend.entity.RefreshTokenSession;
import com.ginotoro.backend.repository.RefreshTokenSessionRepository;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.http.HttpServletResponse;

@Service
public class JwtService {

    private static final String TOKEN_USE_CLAIM = "token_use";
    private static final String ACCESS_TOKEN_USE = "access";
    private static final String REFRESH_TOKEN_USE = "refresh";
    private static final String REFRESH_COOKIE_NAME = "refreshToken";

    private final ApplicationProperties properties;
    private final RefreshTokenSessionRepository refreshTokenSessionRepository;

    public JwtService(ApplicationProperties properties,
            RefreshTokenSessionRepository refreshTokenSessionRepository) {
        this.properties = properties;
        this.refreshTokenSessionRepository = refreshTokenSessionRepository;
    }

    public String generateAccessToken(String email) {
        return createToken(email, ACCESS_TOKEN_USE, properties.getAccessExpiration());
    }

    @Transactional
    public void setRefreshToken(String email, HttpServletResponse response) {
        refreshTokenSessionRepository.deleteExpired(LocalDateTime.now());
        String token = createToken(email, REFRESH_TOKEN_USE, properties.getRefreshExpiration());
        LocalDateTime expiresAt = LocalDateTime.now().plusNanos(properties.getRefreshExpiration() * 1_000_000L);

        RefreshTokenSession session = new RefreshTokenSession();
        session.setEmail(email);
        session.setTokenHash(hashToken(token));
        session.setExpiresAt(expiresAt);
        refreshTokenSessionRepository.save(session);

        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, token)
                .httpOnly(true)
                .secure(properties.getCookieSecure())
                .sameSite(properties.getCookieSameSite())
                .path("/")
                .maxAge(Duration.ofMillis(properties.getRefreshExpiration()))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    @Transactional
    public String consumeRefreshToken(String token) {
        Claims claims = parseToken(token, REFRESH_TOKEN_USE);
        String email = claims.getSubject();
        int revoked = refreshTokenSessionRepository.revokeIfActive(
                hashToken(token), LocalDateTime.now());
        if (revoked != 1) {
            throw new JwtException("Refresh token has already been used or revoked");
        }
        return email;
    }

    public String getAccessTokenEmail(String token) {
        return parseToken(token, ACCESS_TOKEN_USE).getSubject();
    }

    public void clearRefreshToken(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(properties.getCookieSecure())
                .sameSite(properties.getCookieSameSite())
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String createToken(String email, String tokenUse, Long expirationMillis) {
        return Jwts.builder()
                .subject(email)
                .claim(TOKEN_USE_CLAIM, tokenUse)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMillis))
                .signWith(properties.getSecretKey())
                .compact();
    }

    private Claims parseToken(String token, String expectedTokenUse) {
        Claims claims = Jwts.parser()
                .verifyWith(properties.getSecretKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        if (!expectedTokenUse.equals(claims.get(TOKEN_USE_CLAIM, String.class))) {
            throw new JwtException("JWT is not valid for this purpose");
        }
        return claims;
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
