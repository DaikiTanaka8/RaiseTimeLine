package com.raisetimeline.config;

import com.raisetimeline.security.JwtAuthenticationFilter;
import com.raisetimeline.security.JwtProperties;
import com.raisetimeline.security.JwtService;
import com.raisetimeline.security.RestSecurityErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 認証・認可の設定. アクセストークン（JWT）を HttpOnly Cookie で受け取るステートレス構成.
 *
 * <p>リフレッシュトークンは /api/auth/refresh・/api/auth/logout の中だけで扱う（AuthController）.
 *
 * <p>CSRF は SameSite=Lax の Cookie と、状態を変える API を JSON 限定にすることで防ぐ
 * （docs/技術スタック.md 3 章）ため、Spring Security の CSRF トークンは使わない.
 */
@Configuration
public class SecurityConfig {

  /** API の認可ルール. /api/** はログイン必須（登録・ログイン・再発行・ログアウトを除く）. */
  @Bean
  public SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      JwtService jwtService,
      JwtProperties jwtProperties,
      RestSecurityErrorHandler errorHandler) throws Exception {
    http
        .csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .requestCache(AbstractHttpConfigurer::disable)
        .exceptionHandling(e -> e
            .authenticationEntryPoint(errorHandler)
            .accessDeniedHandler(errorHandler))
        .authorizeHttpRequests(auth -> auth
            .requestMatchers(HttpMethod.POST,
                "/api/auth/signup", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout")
            .permitAll()
            .requestMatchers("/api/**").authenticated()
            // エラーページなど API 以外
            .anyRequest().permitAll())
        .addFilterBefore(
            new JwtAuthenticationFilter(jwtService, jwtProperties.accessCookieName()),
            UsernamePasswordAuthenticationFilter.class);
    return http.build();
  }

  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }
}
