package com.ginotoro.backend.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ginotoro.backend.dto.AuthUserDto;
import com.ginotoro.backend.dto.LoginUserDto;
import com.ginotoro.backend.dto.RegisterUserDto;
import com.ginotoro.backend.entity.UserM;
import com.ginotoro.backend.security.UserDetailsImpl;
import com.ginotoro.backend.service.AuthService;
import com.ginotoro.backend.service.JwtService;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletResponse;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * API経由のユーザー登録、ログイン、トークン更新およびログアウトを処理します。
 */
@RestController
@RequestMapping("/api")
public class AuthController {

    private final JwtService jwtService;

    private final AuthService authService;

    private final AuthenticationManager authenticationManager;

    /**
     * 認証処理に必要なサービスを設定します。
     *
     * @param jwtService JWTの発行と更新を行うサービス
     * @param authService ユーザー登録とユーザー情報取得を行うサービス
     * @param authenticationManager ログイン資格情報を検証する認証マネージャー
     */
    public AuthController(JwtService jwtService,
            AuthService authService,
            AuthenticationManager authenticationManager) {
        this.jwtService = jwtService;
        this.authService = authService;
        this.authenticationManager = authenticationManager;
    }

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    /**
     * 新しいユーザーを登録します。
     *
     * @param req 登録するユーザーの情報
     * @return 登録結果。登録成功時は200、登録失敗時は400を返します。
     */
    @PostMapping("/signup")
    public ResponseEntity<?> register(@RequestBody RegisterUserDto req) {
        try {
            authService.signup(req);

            return ResponseEntity.ok(Map.of("accessToken", ""));
        } catch (Exception e) {
            log.warn("registerAPI : Signup failed", e);
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "registerAPI : Signup failed"));
        }
    }

    /**
     * メールアドレスとパスワードを検証し、アクセストークンと更新用Cookieを発行します。
     *
     * @param req ログイン資格情報
     * @param res 更新用Cookieを書き込むHTTPレスポンス
     * @return ログイン結果。成功時は200でアクセストークンを返し、資格情報が無効な場合は401、
     *         その他の処理失敗時は500を返します。
     */
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginUserDto req, HttpServletResponse res) {

        try {
            Authentication authentication = (Authentication) authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(req.getEmail(), req.getPassword()));
            UserDetailsImpl user = (UserDetailsImpl) authentication.getPrincipal();
            String accessToken = jwtService.generateAccessToken(user.getUsername());

            jwtService.setRefreshToken(user.getUsername(), res);

            return ResponseEntity.ok(Map.of("accessToken", accessToken));
        } catch (BadCredentialsException e) {
            log.info("loginAPI : Invalid email or password", e);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "loginAPI : Invalid email or password"));
        } catch (Exception e) {
            log.error("loginAPI : Login failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "loginAPI : Login failed"));
        }

    }

    /**
     * 更新用Cookieを一度だけ使用してセッションを失効させ、新しいトークンを発行します。
     *
     * @param refreshToken リクエストに含まれる更新用Cookie。未設定の場合があります。
     * @param response 新しい更新用Cookieを書き込むHTTPレスポンス
     * @return 更新結果。成功時は200でアクセストークンを返し、期限切れ時は401、
     *         未設定または無効なトークンの場合は403、その他の処理失敗時は500を返します。
     */
    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(
            @CookieValue(value = "refreshToken", required = false) String refreshToken,
            HttpServletResponse response) {
        if (refreshToken == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "refreshAPI : No refresh token"));
        }
        try {

            String email = jwtService.consumeRefreshToken(refreshToken);
            String newAccessToken = jwtService.generateAccessToken(email);
            jwtService.setRefreshToken(email, response);

            return ResponseEntity.ok(Map.of("accessToken", newAccessToken));

        } catch (ExpiredJwtException e) {
            log.info("refreshAPI : Refresh token expired", e);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "refreshAPI : Refresh token expired"));
        } catch (JwtException e) {
            log.warn("refreshAPI : Invalid refresh token", e);
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "refreshAPI : Invalid refresh token"));
        } catch (Exception e) {
            log.error("refreshAPI : Server error", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "refreshAPI : Server error"));
        }

    }

    /**
     * 認証済みユーザーの情報と新しいアクセストークンを返します。
     *
     * @param userDetails 現在の認証ユーザー。認証されていない場合は{@code null}です。
     * @return ユーザー情報とアクセストークン。未認証時は401、認証トークンが無効な場合は403、
     *         その他の処理失敗時は500を返します。
     */
    @GetMapping("/user")
    public ResponseEntity<?> user(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "userAPI : Authentication required"));
        }

        try {
            UserM userInfo = authService.getUserInfo(userDetails.getUsername());
            AuthUserDto userDto = new AuthUserDto();
            userDto.setEmail(userInfo.getEmail());
            userDto.setDisplayname(userInfo.getDisplayName());
            String newAccessToken = jwtService.generateAccessToken(userInfo.getEmail());

            return ResponseEntity.ok(Map.of("user", userDto, "accessToken", newAccessToken));

        } catch (ExpiredJwtException e) {
            log.info("userAPI : Access token expired", e);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "userAPI ：Access token expired"));
        } catch (JwtException e) {
            log.warn("userAPI : Invalid refresh token", e);
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "userAPI ：Invalid refresh token"));
        } catch (Exception e) {
            log.error("userAPI : Server error", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "userAPI ：Server error"));
        }

    }

    /**
     * 更新用セッションを失効させ、更新用Cookieを削除します。
     *
     * @param refreshToken リクエストに含まれる更新用Cookie。未設定または無効でも処理を継続します。
     * @param response 更新用Cookieを削除するHTTPレスポンス
     * @return Cookie削除後に返すログアウト完了メッセージ（HTTP 200）
     */
    @PostMapping("/logout")
    public ResponseEntity<?> logout(
            @CookieValue(value = "refreshToken", required = false) String refreshToken,
            HttpServletResponse response) {
        if (refreshToken != null) {
            try {
                jwtService.consumeRefreshToken(refreshToken);
            } catch (JwtException e) {
                log.debug("logoutAPI : Refresh token was already invalid", e);
            }
        }
        jwtService.clearRefreshToken(response);
        return ResponseEntity.ok(Map.of("message", "Logged out"));
    }

}
