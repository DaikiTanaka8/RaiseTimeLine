package com.raisetimeline.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import jakarta.servlet.FilterChain;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

/**
 * RequestLoggingFilter の単体テスト（リクエスト ID とアクセスログ）.
 *
 * <p>実際のパスを残さないこと（差別化ポイント）は StructuredLoggingIntegrationTest でも確かめる.
 */
class RequestLoggingFilterTest {

  private static final String UUID_PATTERN =
      "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

  private final RequestLoggingFilter filter = new RequestLoggingFilter();

  @Test
  void リクエストIDを発行し_処理中のログに付けて_応答ヘッダーで返す() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicReference<String> requestIdInChain = new AtomicReference<>();

    try (LogCapture logs = LogCapture.of(RequestLoggingFilter.class)) {
      filter.doFilter(request("GET", "/api/posts/123"), response,
          (req, res) -> requestIdInChain.set(MDC.get(LogFields.REQUEST_ID)));

      String header = response.getHeader(RequestLoggingFilter.REQUEST_ID_HEADER);
      assertThat(header).matches(UUID_PATTERN);
      assertThat(requestIdInChain.get()).as("処理中のログにも同じ ID が付く").isEqualTo(header);
      assertThat(logs.events().getFirst().getMDCPropertyMap())
          .as("アクセスログにも付く").containsEntry(LogFields.REQUEST_ID, header);
    }
    assertThat(MDC.get(LogFields.REQUEST_ID)).as("終わったら消す（スレッドの使い回しで混ざらない）").isNull();
  }

  @Test
  void リクエストIDは毎回新しく発行し_送られてきた値は使わない() throws Exception {
    MockHttpServletRequest first = request("GET", "/api/posts");
    first.addHeader(RequestLoggingFilter.REQUEST_ID_HEADER, "attacker-chosen-id");
    MockHttpServletResponse firstResponse = new MockHttpServletResponse();
    MockHttpServletResponse secondResponse = new MockHttpServletResponse();

    filter.doFilter(first, firstResponse, (req, res) -> { });
    filter.doFilter(request("GET", "/api/posts"), secondResponse, (req, res) -> { });

    String firstId = firstResponse.getHeader(RequestLoggingFilter.REQUEST_ID_HEADER);
    assertThat(firstId).isNotEqualTo("attacker-chosen-id").matches(UUID_PATTERN);
    assertThat(secondResponse.getHeader(RequestLoggingFilter.REQUEST_ID_HEADER)).isNotEqualTo(firstId);
  }

  @Test
  void アクセスログはルートのひな形で記録し_実際のパスは残さない() throws Exception {
    MockHttpServletRequest request = request("GET", "/api/posts/123");
    request.setQueryString("tab=all");
    request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/posts/{id}");
    request.setAttribute(LogFields.USER_ID, 42L);

    ILoggingEvent event = runAndCapture(request, (req, res) ->
        ((MockHttpServletResponse) res).setStatus(200));

    assertThat(event.getLevel()).isEqualTo(Level.INFO);
    assertThat(event.getFormattedMessage()).matches("GET /api/posts/\\{id} 200 \\d+ms");
    Map<String, Object> values = LogCapture.keyValues(event);
    assertThat(values)
        .containsEntry(LogFields.EVENT, "http.request")
        .containsEntry(LogFields.HTTP_METHOD, "GET")
        .containsEntry(LogFields.HTTP_ROUTE, "/api/posts/{id}")
        .containsEntry(LogFields.HTTP_STATUS, 200)
        .containsEntry(LogFields.USER_ID, 42L);
    assertThat((Long) values.get(LogFields.DURATION)).isGreaterThanOrEqualTo(0L);
    assertThat(event.getFormattedMessage() + values).doesNotContain("123").doesNotContain("tab=all");
  }

  @Test
  void コントローラーに届かなかったリクエストのルートはunmatchedで_未ログインならユーザーIDを出さない()
      throws Exception {
    ILoggingEvent event = runAndCapture(request("GET", "/api/users/alice"), (req, res) ->
        ((MockHttpServletResponse) res).setStatus(401));

    Map<String, Object> values = LogCapture.keyValues(event);
    assertThat(values)
        .containsEntry(LogFields.HTTP_ROUTE, RequestLoggingFilter.UNMATCHED_ROUTE)
        .containsEntry(LogFields.HTTP_STATUS, 401)
        .doesNotContainKey(LogFields.USER_ID);
    assertThat(event.getFormattedMessage()).doesNotContain("alice");
  }

  @Test
  void 後続で例外が起きたら状態コード500として記録し_例外はそのまま投げる() throws Exception {
    MockHttpServletRequest request = request("POST", "/api/posts");
    request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/posts");

    try (LogCapture logs = LogCapture.of(RequestLoggingFilter.class)) {
      assertThatThrownBy(() -> filter.doFilter(request, new MockHttpServletResponse(),
          (req, res) -> {
            throw new IllegalStateException("boom");
          }))
          .isInstanceOf(IllegalStateException.class);

      assertThat(LogCapture.keyValues(logs.events().getFirst()))
          .containsEntry(LogFields.HTTP_STATUS, 500);
    }
    assertThat(MDC.get(LogFields.REQUEST_ID)).isNull();
  }

  private ILoggingEvent runAndCapture(MockHttpServletRequest request, FilterChain chain)
      throws Exception {
    try (LogCapture logs = LogCapture.of(RequestLoggingFilter.class)) {
      filter.doFilter(request, new MockHttpServletResponse(), chain);
      assertThat(logs.events()).as("1 リクエストにつき 1 行").hasSize(1);
      return logs.events().getFirst();
    }
  }

  private static MockHttpServletRequest request(String method, String uri) {
    return new MockHttpServletRequest(method, uri);
  }
}
