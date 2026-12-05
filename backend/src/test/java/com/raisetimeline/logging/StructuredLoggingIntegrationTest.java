package com.raisetimeline.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import com.raisetimeline.IntegrationTestBase;
import com.raisetimeline.exception.GlobalExceptionHandler;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * ログの結合テスト（docs/ログ設計.md）. 実際の API を呼んで、出たログを確かめる.
 *
 * <ul>
 *   <li>アクセスログはルートのひな形で記録し、投稿 ID・handle を残さない（差別化ポイント: 閲覧数をログ集計もしない）
 *   <li>ログイン中のユーザー ID とリクエスト ID が、そのリクエストの間のログに付く
 *   <li>ログイン失敗のログに、入力されたメールアドレスを出さない
 * </ul>
 */
class StructuredLoggingIntegrationTest extends IntegrationTestBase {

  @Autowired
  private MockMvc mockMvc;

  private long alice;
  private long postId;

  @BeforeEach
  void createData() {
    alice = insertUser("alice", "アリス");
    long bob = insertUser("bob", "ボブ");
    postId = insertPost(bob, "ボブの投稿", LocalDateTime.of(2026, 11, 1, 12, 0));
  }

  @Test
  void 投稿詳細のアクセスログはルートのひな形とユーザーIDで記録し_投稿IDは残さない() throws Exception {
    try (LogCapture logs = LogCapture.of(RequestLoggingFilter.class)) {
      String requestId = mockMvc.perform(get("/api/posts/{id}", postId).cookie(accessCookie(alice)))
          .andExpect(status().isOk())
          .andExpect(header().exists(RequestLoggingFilter.REQUEST_ID_HEADER))
          .andReturn().getResponse().getHeader(RequestLoggingFilter.REQUEST_ID_HEADER);

      ILoggingEvent event = single(logs.events(RequestLoggingFilter.EVENT_NAME));
      Map<String, Object> values = LogCapture.keyValues(event);
      assertThat(values)
          .containsEntry(LogFields.HTTP_METHOD, "GET")
          .containsEntry(LogFields.HTTP_ROUTE, "/api/posts/{id}")
          .containsEntry(LogFields.HTTP_STATUS, 200)
          .containsEntry(LogFields.USER_ID, alice);
      assertThat(event.getFormattedMessage()).startsWith("GET /api/posts/{id} 200 ");
      assertThat(event.getMDCPropertyMap()).containsEntry(LogFields.REQUEST_ID, requestId);
    }
  }

  @Test
  void プロフィールのアクセスログにhandleを残さない() throws Exception {
    try (LogCapture logs = LogCapture.of(RequestLoggingFilter.class)) {
      mockMvc.perform(get("/api/users/{handle}", "bob").cookie(accessCookie(alice)))
          .andExpect(status().isOk());

      ILoggingEvent event = single(logs.events(RequestLoggingFilter.EVENT_NAME));
      assertThat(LogCapture.keyValues(event))
          .containsEntry(LogFields.HTTP_ROUTE, "/api/users/{handle}");
      assertThat(event.getFormattedMessage() + LogCapture.keyValues(event)).doesNotContain("bob");
    }
  }

  @Test
  void 未ログインで入口で弾かれたリクエストはunmatchedで記録する() throws Exception {
    try (LogCapture logs = LogCapture.of(RequestLoggingFilter.class)) {
      mockMvc.perform(get("/api/posts/{id}", postId)).andExpect(status().isUnauthorized());

      assertThat(LogCapture.keyValues(single(logs.events(RequestLoggingFilter.EVENT_NAME))))
          .containsEntry(LogFields.HTTP_ROUTE, RequestLoggingFilter.UNMATCHED_ROUTE)
          .containsEntry(LogFields.HTTP_STATUS, 401)
          .doesNotContainKey(LogFields.USER_ID);
    }
  }

  @Test
  void ログイン失敗はイベントとして記録し_メールアドレスは出さない() throws Exception {
    try (LogCapture handlerLogs = LogCapture.of(GlobalExceptionHandler.class);
         LogCapture accessLogs = LogCapture.of(RequestLoggingFilter.class)) {
      mockMvc.perform(post("/api/auth/login")
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"email\":\"nobody@example.com\",\"password\":\"wrong-pass-1\"}"))
          .andExpect(status().isUnauthorized());

      assertThat(single(handlerLogs.events("auth.login_failed")).getLevel()).isEqualTo(Level.INFO);
      for (ILoggingEvent event : concat(handlerLogs.events(), accessLogs.events())) {
        assertThat(event.getFormattedMessage() + LogCapture.keyValues(event)
            + event.getMDCPropertyMap())
            .doesNotContain("nobody@example.com")
            .doesNotContain("wrong-pass-1");
      }
    }
  }

  @Test
  void 他人の投稿の削除はWARNで記録し_ログイン中のユーザーIDが付く() throws Exception {
    try (LogCapture logs = LogCapture.of(GlobalExceptionHandler.class)) {
      mockMvc.perform(delete("/api/posts/{id}", postId).cookie(accessCookie(alice)))
          .andExpect(status().isForbidden());

      ILoggingEvent event = single(logs.events("auth.forbidden"));
      assertThat(event.getLevel()).isEqualTo(Level.WARN);
      assertThat(event.getMDCPropertyMap())
          .containsEntry(LogFields.USER_ID, String.valueOf(alice))
          .containsKey(LogFields.REQUEST_ID);
    }
  }

  private static ILoggingEvent single(List<ILoggingEvent> events) {
    assertThat(events).hasSize(1);
    return events.getFirst();
  }

  private static List<ILoggingEvent> concat(List<ILoggingEvent> a, List<ILoggingEvent> b) {
    return Stream.concat(a.stream(), b.stream()).toList();
  }
}
