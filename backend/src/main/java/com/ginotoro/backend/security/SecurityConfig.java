package com.ginotoro.backend.security;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.ginotoro.backend.config.ApplicationProperties;

/**
 * JWT認証を使うステートレスなSpring Security設定を構成します。
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final AuthenticationProvider authenticationProvider;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final UserDetailsService userDetailsService;
    private final ApplicationProperties properties;

    /**
     * 認証プロバイダー、JWTフィルター、ユーザー検索および環境設定を受け取ります。
     *
     * @param authenticationProvider ログイン資格情報を検証するプロバイダー
     * @param jwtAuthenticationFilter リクエストのJWTを検証するフィルター
     * @param userDetailsService メールアドレスからユーザー情報を取得するサービス
     * @param properties CORSに使用する環境別設定
     */
    public SecurityConfig(
            AuthenticationProvider authenticationProvider,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            UserDetailsService userDetailsService,
            ApplicationProperties properties) {
        this.authenticationProvider = authenticationProvider;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.userDetailsService = userDetailsService;
        this.properties = properties;
    }

    /**
     * 公開エンドポイント、認証要否およびJWTフィルターの順序を設定します。
     *
     * @param http Spring SecurityのHTTP設定ビルダー
     * @return アプリケーションに適用するセキュリティフィルターチェーン
     * @throws Exception フィルターチェーンの構築に失敗した場合
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/health", "/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers("/api/signup", "/api/login", "/api/refresh", "/api/logout").permitAll()
                        .anyRequest().authenticated())
                .userDetailsService(userDetailsService)
                .sessionManagement(management -> management.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationProvider(authenticationProvider)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * 設定済みのオリジンと環境に応じたヘッダーを使ってCORS設定を作成します。
     *
     * @return すべてのパスに適用するCORS設定ソース
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOrigins(List.of(properties.getUri()));
        configuration.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        if (properties.getEnvironment().equals("prod")) {
            configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Origin"));
        } else {
            configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With"));
        }
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
