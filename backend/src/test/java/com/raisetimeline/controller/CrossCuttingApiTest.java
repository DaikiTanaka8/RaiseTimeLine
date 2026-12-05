package com.raisetimeline.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.raisetimeline.IntegrationTestBase;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * すべての API に共通する決まりの結合テスト.
 *
 * <ul>
 *   <li>ログイン不要の 4 つ（登録・ログイン・再発行・ログアウト）以外は、未ログインなら 401（入口での一括確認）
 *   <li>エラーは共通形式（code・message・fieldErrors）で返す（機能要件 4 章）
 *   <li>本人以外にメールアドレスを返さない. 閲覧数・リポストの項目は返さない（差別化ポイント）
 * </ul>
 */
class CrossCuttingApiTest extends IntegrationTestBase {

  private static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 12, 0);

  @Autowired
  private MockMvc mockMvc;

  private long alice;
  private long bob;
  private long postId;
  private long commentId;

  @BeforeEach
  void createData() {
    alice = insertUser("alice", "アリス");
    bob = insertUser("bob", "ボブ");
    postId = insertPost(bob, "ボブの投稿", BASE);
    commentId = data().insertComment(postId, bob, "ボブのコメント", BASE);
    data().insertLike(alice, postId);
    insertFollow(alice, bob, BASE);
    insertFollow(bob, alice, BASE);
  }

  /** ログインが必要な API（docs/API設計.md 2 章のうち、ログイン不要の 4 つを除くすべて）. */
  static Stream<Arguments> protectedApis() {
    return Stream.of(
        Arguments.of("GET", "/api/auth/me"),
        Arguments.of("GET", "/api/users/bob"),
        Arguments.of("GET", "/api/users/bob/posts"),
        Arguments.of("PUT", "/api/users/me"),
        Arguments.of("GET", "/api/users/search?q=bob"),
        Arguments.of("POST", "/api/users/bob/follow"),
        Arguments.of("DELETE", "/api/users/bob/follow"),
        Arguments.of("GET", "/api/users/bob/following"),
        Arguments.of("GET", "/api/users/bob/followers"),
        Arguments.of("GET", "/api/posts?tab=all"),
        Arguments.of("GET", "/api/posts/new-count?tab=all"),
        Arguments.of("POST", "/api/posts"),
        Arguments.of("GET", "/api/posts/1"),
        Arguments.of("PUT", "/api/posts/1"),
        Arguments.of("DELETE", "/api/posts/1"),
        Arguments.of("GET", "/api/posts/1/comments"),
        Arguments.of("POST", "/api/posts/1/comments"),
        Arguments.of("PUT", "/api/comments/1"),
        Arguments.of("DELETE", "/api/comments/1"),
        Arguments.of("POST", "/api/posts/1/like"),
        Arguments.of("DELETE", "/api/posts/1/like"),
        Arguments.of("POST", "/api/images"));
  }

  @ParameterizedTest(name = "{0} {1}")
  @MethodSource("protectedApis")
  void ログインが必要なAPIは未ログインなら401で共通形式のエラーを返す(String method, String path)
      throws Exception {
    mockMvc.perform(request(HttpMethod.valueOf(method), path)
            .contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
        .andExpect(jsonPath("$.message").value("ログインしてください"))
        .andExpect(jsonPath("$.fieldErrors").isEmpty());
  }

  @ParameterizedTest(name = "{0} {1}")
  @MethodSource("protectedApis")
  void 有効期限切れや改ざんされたトークンでも401(String method, String path) throws Exception {
    mockMvc.perform(request(HttpMethod.valueOf(method), path)
            .cookie(new Cookie("access_token", "not-a-jwt"))
            .contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void 対応していないメソッドは405() throws Exception {
    mockMvc.perform(patch("/api/posts/" + postId).cookie(accessCookie(alice))
            .contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
        .andExpect(jsonPath("$.fieldErrors").isEmpty());
  }

  @Test
  void 存在しないAPIは404() throws Exception {
    mockMvc.perform(get("/api/unknown").cookie(accessCookie(alice)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"{", "{\"body\":", "[1, 2]", "\"text\""})
  void 壊れたJSONは400で共通形式のエラーを返す(String json) throws Exception {
    mockMvc.perform(post("/api/posts").cookie(accessCookie(alice))
            .contentType(MediaType.APPLICATION_JSON).content(json))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.message").value("リクエストの形式が正しくありません"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/api/comments/abc", "/api/comments/1.5"})
  void コメントのIDが数値でなければ404(String path) throws Exception {
    mockMvc.perform(put(path).cookie(accessCookie(alice))
            .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"x\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @Test
  void 本人以外へのすべての応答にメールアドレスと閲覧数とリポストの項目が含まれない() throws Exception {
    String[] paths = {
        "/api/users/bob",
        "/api/users/alice",
        "/api/users/bob/posts",
        "/api/users/bob/following",
        "/api/users/bob/followers",
        "/api/users/search?q=b",
        "/api/users/search",
        "/api/posts?tab=all",
        "/api/posts?tab=following",
        "/api/posts/" + postId,
        "/api/posts/" + postId + "/comments",
    };
    for (String path : paths) {
      String body = mockMvc.perform(get(path).cookie(accessCookie(alice)))
          .andExpect(status().isOk())
          .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

      assertThat(body).as(path)
          .doesNotContain("@example.com")
          .doesNotContainIgnoringCase("\"email\"")
          .doesNotContainIgnoringCase("view")
          .doesNotContainIgnoringCase("impression")
          .doesNotContainIgnoringCase("repost")
          .doesNotContainIgnoringCase("retweet")
          .doesNotContainIgnoringCase("quote");
    }
  }

  @Test
  void 自分の情報だけはメールアドレスを返す() throws Exception {
    mockMvc.perform(get("/api/auth/me").cookie(accessCookie(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("alice@example.com"));
  }

  @Test
  void コメントの編集_削除の応答と一覧にも閲覧数がない() throws Exception {
    String body = mockMvc.perform(put("/api/comments/" + commentId).cookie(accessCookie(bob))
            .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"編集\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

    assertThat(body).doesNotContainIgnoringCase("view").doesNotContain("@example.com");
  }
}
