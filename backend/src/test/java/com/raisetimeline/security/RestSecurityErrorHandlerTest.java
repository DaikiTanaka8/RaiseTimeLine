package com.raisetimeline.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * RestSecurityErrorHandler の単体テスト. Spring Security の入口で弾いたときも共通のエラー形式（JSON）で返す.
 */
class RestSecurityErrorHandlerTest {

  private final ObjectMapper objectMapper = JsonMapper.builder().build();
  private final RestSecurityErrorHandler handler = new RestSecurityErrorHandler(objectMapper);

  @Test
  void 未ログインは401で共通形式のJSON() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();

    handler.commence(new MockHttpServletRequest(), response,
        new InsufficientAuthenticationException("no token"));

    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(response.getContentType()).startsWith("application/json");
    JsonNode body = objectMapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
    assertThat(body.get("code").asString()).isEqualTo("UNAUTHORIZED");
    assertThat(body.get("message").asString()).isEqualTo("ログインしてください");
    assertThat(body.get("fieldErrors").isEmpty()).isTrue();
  }

  @Test
  void 権限がなければ403で共通形式のJSON() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();

    handler.handle(new MockHttpServletRequest(), response, new AccessDeniedException("denied"));

    assertThat(response.getStatus()).isEqualTo(403);
    JsonNode body = objectMapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
    assertThat(body.get("code").asString()).isEqualTo("FORBIDDEN");
    assertThat(body.get("message").asString()).isEqualTo("この操作は許可されていません");
  }
}
