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

/**
 * アクセストークンと更新用トークンの発行、検証およびセッション管理を行います。
 * 更新用トークンの値はCookieで受け渡し、データベースにはハッシュ値を保存します。
 */
@Service
public class JwtService {

    private static final String TOKEN_USE_CLAIM = "token_use";
    private static final String ACCESS_TOKEN_USE = "access";
    private static final String REFRESH_TOKEN_USE = "refresh";
    private static final String REFRESH_COOKIE_NAME = "refreshToken";

    private final ApplicationProperties properties;
    private final RefreshTokenSessionRepository refreshTokenSessionRepository;

    /**
     * トークン設定と更新用セッションのリポジトリを設定します。
     *
     * @param properties JWT署名鍵、有効期限およびCookie設定
     * @param refreshTokenSessionRepository 更新用セッションの永続化先
     */
    public JwtService(ApplicationProperties properties,
            RefreshTokenSessionRepository refreshTokenSessionRepository) {
        this.properties = properties;
        this.refreshTokenSessionRepository = refreshTokenSessionRepository;
    }

    /**
     * 指定したユーザーのアクセストークンを発行します。
     *
     * @param email トークンのsubjectに設定するユーザーのメールアドレス
     * @return 署名済みアクセストークン
     */
    public String generateAccessToken(String email) {
        return createToken(email, ACCESS_TOKEN_USE, properties.getAccessExpiration());
    }

    /**
     * 更新用トークンのセッションを保存し、トークンをHttpOnly Cookieに設定します。
     *
     * @param email トークンに紐づけるユーザーのメールアドレス
     * @param response 更新用Cookieを書き込むHTTPレスポンス
     */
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

    /**
     * 有効な更新用トークンを検証して一度だけ使用し、対応するセッションを失効させます。
     *
     * @param token 検証する更新用トークン
     * @return トークンのsubjectに設定されたユーザーのメールアドレス
     * @throws JwtException トークンが無効、期限切れ、使用済み、または失効済みの場合
     */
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

    /**
     * 有効なアクセストークンからユーザーのメールアドレスを取得します。
     *
     * @param token 検証するアクセストークン
     * @return トークンのsubjectに設定されたユーザーのメールアドレス
     * @throws JwtException トークンの署名、有効期限、または用途が無効な場合
     */
    public String getAccessTokenEmail(String token) {
        return parseToken(token, ACCESS_TOKEN_USE).getSubject();
    }

    /**
     * 更新用Cookieを無効化するSet-Cookieヘッダーをレスポンスに追加します。
     *
     * @param response Cookie削除ヘッダーを書き込むHTTPレスポンス
     */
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

    /**
     * 用途と有効期限を指定して署名済みJWTを生成します。
     *
     * @param email JWTのsubjectに設定するユーザーのメールアドレス
     * @param tokenUse JWTの用途を示すclaim値
     * @param expirationMillis 発行時刻からの有効期間（ミリ秒）
     * @return 署名済みJWT
     */
    private String createToken(String email, String tokenUse, Long expirationMillis) {
        return Jwts.builder()
                .subject(email)
                .claim(TOKEN_USE_CLAIM, tokenUse)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMillis))
                .signWith(properties.getSecretKey())
                .compact();
    }

    /**
     * JWTの署名、有効期限および用途を検証してclaimを返します。
     *
     * @param token 検証するJWT
     * @param expectedTokenUse 期待するJWTの用途
     * @return 検証済みJWTのclaim
     * @throws JwtException JWTの署名、有効期限、または用途が無効な場合
     */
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

    /**
     * トークンをSHA-256でハッシュ化し、16進数文字列に変換します。
     *
     * @param token ハッシュ化するトークン
     * @return SHA-256ダイジェストの16進数表現
     * @throws IllegalStateException SHA-256アルゴリズムを利用できない場合
     */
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
