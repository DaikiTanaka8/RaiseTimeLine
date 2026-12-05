package com.raisetimeline.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.raisetimeline.logging.LogFields;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * JwtAuthenticationFilter の単体テスト（F02）. Cookie の有無・トークンの正否の分岐をすべて通す.
 *
 * <p>どの場合もリクエストは次に進める（ログイン必須かどうかの判定は Spring Security の入口で行う）.
 */
class JwtAuthenticationFilterTest {

  private static final String SECRET = "test-only-dummy-secret-do-not-use-in-production-0123456789";
  private static final Instant NOW = Instant.parse("2026-11-27T00:00:00Z");

  private final JwtService jwtService = serviceAt(NOW);
  private final JwtAuthenticationFilter filter =
      new JwtAuthenticationFilter(jwtService, "access_token");

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void 有効なトークンならユーザーIDをログイン状態にする() throws Exception {
    MockFilterChain chain = run(new Cookie("access_token", jwtService.issue(42)));

    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    assertThat(authentication).isNotNull();
    assertThat(authentication.isAuthenticated()).isTrue();
    assertThat(authentication.getPrincipal()).isEqualTo(new AuthUser(42));
    assertThat(chain.getRequest()).as("次のフィルターに進む").isNotNull();
  }

  @Test
  void ログイン中のユーザーIDを処理中のログとアクセスログに渡し_終わったらMDCから消す() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/posts");
    request.setCookies(new Cookie("access_token", jwtService.issue(42)));
    AtomicReference<String> userIdInChain = new AtomicReference<>();

    filter.doFilter(request, new MockHttpServletResponse(),
        (req, res) -> userIdInChain.set(MDC.get(LogFields.USER_ID)));

    assertThat(userIdInChain.get()).isEqualTo("42");
    assertThat(request.getAttribute(LogFields.USER_ID)).as("アクセスログ用").isEqualTo(42L);
    assertThat(MDC.get(LogFields.USER_ID)).as("スレッドの使い回しで別のリクエストに混ざらない").isNull();
  }

  @Test
  void ログインしていなければユーザーIDをログに渡さない() throws Exception {
    MockFilterChain chain = run();

    assertThat(chain.getRequest().getAttribute(LogFields.USER_ID)).isNull();
    assertThat(MDC.get(LogFields.USER_ID)).isNull();
  }

  @Test
  void Cookieがなければログイン状態にせず次に進む() throws Exception {
    MockFilterChain chain = run();

    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    assertThat(chain.getRequest()).isNotNull();
  }

  @Test
  void Cookieの値が空ならログイン状態にしない() throws Exception {
    run(new Cookie("access_token", ""));

    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
  }

  @Test
  void 改ざんされたトークンならログイン状態にせず次に進む() throws Exception {
    String token = jwtService.issue(42);
    MockFilterChain chain = run(new Cookie("access_token", token.substring(0, token.length() - 2)));

    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    assertThat(chain.getRequest()).isNotNull();
  }

  @Test
  void 期限切れのトークンならログイン状態にしない() throws Exception {
    String expired = serviceAt(NOW.minus(Duration.ofMinutes(16))).issue(42);

    run(new Cookie("access_token", expired));

    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
  }

  @Test
  void 別の名前のCookieに入ったトークンは使わない() throws Exception {
    run(new Cookie("refresh_token", jwtService.issue(42)));

    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
  }

  private MockFilterChain run(Cookie... cookies) throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/posts");
    if (cookies.length > 0) {
      request.setCookies(cookies);
    }
    MockFilterChain chain = new MockFilterChain();
    filter.doFilter(request, new MockHttpServletResponse(), chain);
    return chain;
  }

  private static JwtService serviceAt(Instant now) {
    var props = new JwtProperties(
        SECRET, Duration.ofMinutes(15), Duration.ofDays(7), "access_token", "refresh_token", false);
    return new JwtService(props, Clock.fixed(now, ZoneOffset.UTC));
  }
}
