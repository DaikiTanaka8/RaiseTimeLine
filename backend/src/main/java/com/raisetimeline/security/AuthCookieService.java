package com.raisetimeline.security;

import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * ログイン Cookie（HttpOnly・SameSite=Lax）を作る.
 */
@Component
public class AuthCookieService {

  private final JwtProperties properties;

  public AuthCookieService(JwtProperties properties) {
    this.properties = properties;
  }

  /** JWT を入れたログイン Cookie. */
  public ResponseCookie create(String token) {
    return base(token).maxAge(properties.expiration()).build();
  }

  /** ログアウト用. 同じ名前・属性で Max-Age=0 にしてブラウザから消す. */
  public ResponseCookie clear() {
    return base("").maxAge(Duration.ZERO).build();
  }

  private ResponseCookie.ResponseCookieBuilder base(String value) {
    return ResponseCookie.from(properties.cookieName(), value)
        .httpOnly(true)
        .secure(properties.cookieSecure())
        .sameSite("Lax")
        .path("/");
  }
}
