package com.raisetimeline.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Optional;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

/**
 * ログイン Cookie（アクセストークン・リフレッシュトークン. どちらも HttpOnly）を作る・読む.
 *
 * <ul>
 *   <li>アクセストークン: SameSite=Lax・Path=/（すべての API に送る）
 *   <li>リフレッシュトークン: SameSite=Strict・Path=/api/auth（再発行・ログアウトの API にだけ送る）
 * </ul>
 */
@Component
public class AuthCookieService {

  /** リフレッシュトークンを送る範囲. /api/auth/refresh と /api/auth/logout が含まれる. */
  static final String REFRESH_COOKIE_PATH = "/api/auth";

  private final JwtProperties properties;

  public AuthCookieService(JwtProperties properties) {
    this.properties = properties;
  }

  /** アクセストークン（JWT）を入れた Cookie. */
  public ResponseCookie accessCookie(String token) {
    return accessBase(token).maxAge(properties.accessExpiration()).build();
  }

  /** リフレッシュトークンを入れた Cookie. */
  public ResponseCookie refreshCookie(String token) {
    return refreshBase(token).maxAge(properties.refreshExpiration()).build();
  }

  /** ログアウト用. 同じ名前・属性で Max-Age=0 にしてブラウザから消す. */
  public ResponseCookie clearAccess() {
    return accessBase("").maxAge(Duration.ZERO).build();
  }

  /** ログアウト用. 同じ名前・Path で Max-Age=0 にしてブラウザから消す. */
  public ResponseCookie clearRefresh() {
    return refreshBase("").maxAge(Duration.ZERO).build();
  }

  /** リクエストのリフレッシュトークン. */
  public Optional<String> readRefreshToken(HttpServletRequest request) {
    Cookie cookie = WebUtils.getCookie(request, properties.refreshCookieName());
    return Optional.ofNullable(cookie).map(Cookie::getValue).filter(v -> !v.isEmpty());
  }

  private ResponseCookie.ResponseCookieBuilder accessBase(String value) {
    return ResponseCookie.from(properties.accessCookieName(), value)
        .httpOnly(true)
        .secure(properties.cookieSecure())
        .sameSite("Lax")
        .path("/");
  }

  private ResponseCookie.ResponseCookieBuilder refreshBase(String value) {
    return ResponseCookie.from(properties.refreshCookieName(), value)
        .httpOnly(true)
        .secure(properties.cookieSecure())
        .sameSite("Strict")
        .path(REFRESH_COOKIE_PATH);
  }
}
