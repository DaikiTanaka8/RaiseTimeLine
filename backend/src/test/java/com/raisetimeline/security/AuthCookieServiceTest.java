package com.raisetimeline.security;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * AuthCookieService の単体テスト（F02）. Cookie の属性（HttpOnly・SameSite・Path・Max-Age・Secure）を確かめる.
 */
class AuthCookieServiceTest {

  private final AuthCookieService service = serviceWithSecure(false);

  @Test
  void アクセストークンはHttpOnly_SameSiteLax_Path全体_15分() {
    ResponseCookie cookie = service.accessCookie("jwt");

    assertThat(cookie.getName()).isEqualTo("access_token");
    assertThat(cookie.getValue()).isEqualTo("jwt");
    assertThat(cookie.isHttpOnly()).isTrue();
    assertThat(cookie.getSameSite()).isEqualTo("Lax");
    assertThat(cookie.getPath()).isEqualTo("/");
    assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofMinutes(15));
    assertThat(cookie.isSecure()).isFalse();
  }

  @Test
  void リフレッシュトークンはHttpOnly_SameSiteStrict_Pathは認証APIだけ_7日() {
    ResponseCookie cookie = service.refreshCookie("raw");

    assertThat(cookie.getName()).isEqualTo("refresh_token");
    assertThat(cookie.isHttpOnly()).isTrue();
    assertThat(cookie.getSameSite()).isEqualTo("Strict");
    assertThat(cookie.getPath()).isEqualTo("/api/auth");
    assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofDays(7));
  }

  @Test
  void ログアウト用のCookieは同じ名前とPathで値が空_MaxAgeが0() {
    ResponseCookie access = service.clearAccess();
    ResponseCookie refresh = service.clearRefresh();

    assertThat(access.getName()).isEqualTo("access_token");
    assertThat(access.getValue()).isEmpty();
    assertThat(access.getPath()).isEqualTo("/");
    assertThat(access.getMaxAge()).isZero();
    assertThat(refresh.getName()).isEqualTo("refresh_token");
    assertThat(refresh.getValue()).isEmpty();
    assertThat(refresh.getPath()).isEqualTo("/api/auth");
    assertThat(refresh.getMaxAge()).isZero();
  }

  @Test
  void 本番の設定ではSecure属性を付ける() {
    AuthCookieService secure = serviceWithSecure(true);

    assertThat(secure.accessCookie("jwt").isSecure()).isTrue();
    assertThat(secure.refreshCookie("raw").isSecure()).isTrue();
    assertThat(secure.clearAccess().isSecure()).isTrue();
    assertThat(secure.clearRefresh().isSecure()).isTrue();
  }

  @Test
  void リクエストのリフレッシュトークンを読む() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setCookies(new Cookie("access_token", "jwt"), new Cookie("refresh_token", "raw"));

    assertThat(service.readRefreshToken(request)).contains("raw");
  }

  @ParameterizedTest
  @ValueSource(strings = {"none", "empty"})
  void リフレッシュトークンがない_空なら空(String pattern) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    if (pattern.equals("empty")) {
      request.setCookies(new Cookie("refresh_token", ""));
    }

    assertThat(service.readRefreshToken(request)).isEmpty();
  }

  private static AuthCookieService serviceWithSecure(boolean secure) {
    return new AuthCookieService(new JwtProperties(
        "x".repeat(32), Duration.ofMinutes(15), Duration.ofDays(7),
        "access_token", "refresh_token", secure));
  }
}
