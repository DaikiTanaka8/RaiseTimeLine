package com.raisetimeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/**
 * API 仕様書（OpenAPI）の自動生成.
 *
 * <p>実装から生成した仕様を docs/api/openapi.yaml に書き出す（mvn test のたびに最新になる）.
 * API を変えたら、このテストで再生成したファイルも一緒にコミットする.
 * あわせて、差別化ポイント（閲覧数・リポストを扱わない）とメールアドレスの非公開を仕様書の上で確かめる.
 */
class OpenApiDocumentTest extends IntegrationTestBase {

  /** 書き出し先. テストはモジュール（backend/）を作業ディレクトリにして実行される. */
  private static final Path OUTPUT = Path.of("..", "docs", "api", "openapi.yaml");

  /** CLAUDE.md・docs/API設計.md の API 一覧. */
  private static final Map<String, Set<String>> EXPECTED_OPERATIONS = Map.ofEntries(
      Map.entry("/api/auth/signup", Set.of("post")),
      Map.entry("/api/auth/login", Set.of("post")),
      Map.entry("/api/auth/refresh", Set.of("post")),
      Map.entry("/api/auth/logout", Set.of("post")),
      Map.entry("/api/auth/me", Set.of("get")),
      Map.entry("/api/users/{handle}", Set.of("get")),
      Map.entry("/api/users/{handle}/posts", Set.of("get")),
      Map.entry("/api/users/me", Set.of("put")),
      Map.entry("/api/users/search", Set.of("get")),
      Map.entry("/api/users/{handle}/follow", Set.of("post", "delete")),
      Map.entry("/api/users/{handle}/following", Set.of("get")),
      Map.entry("/api/users/{handle}/followers", Set.of("get")),
      Map.entry("/api/posts", Set.of("get", "post")),
      Map.entry("/api/posts/new-count", Set.of("get")),
      Map.entry("/api/posts/{id}", Set.of("get", "put", "delete")),
      Map.entry("/api/posts/{postId}/comments", Set.of("get", "post")),
      Map.entry("/api/comments/{id}", Set.of("put", "delete")),
      Map.entry("/api/posts/{postId}/like", Set.of("post", "delete")),
      Map.entry("/api/images", Set.of("post")));

  /** ログイン不要の API. それ以外はすべてログイン必須（Cookie 認証）. */
  private static final Set<String> PUBLIC_PATHS = Set.of(
      "/api/auth/signup", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout");

  /** 閲覧数・リポストを思わせる名前（差別化ポイントで作らないもの）. */
  private static final Pattern FORBIDDEN_NAME =
      Pattern.compile("(?i)view|impression|repost|retweet|quote");

  @Autowired
  private MockMvc mockMvc;

  @Test
  void 仕様書を生成してdocsに書き出し_APIが実装と一致する() throws Exception {
    String yaml = fetch("/v3/api-docs.yaml");
    Files.createDirectories(OUTPUT.getParent());
    if (!Files.exists(OUTPUT) || !Files.readString(OUTPUT).equals(yaml)) {
      Files.writeString(OUTPUT, yaml);
    }

    String json = fetch("/v3/api-docs");
    Map<String, Map<String, Object>> paths = JsonPath.read(json, "$.paths");
    Map<String, Set<String>> actual = new TreeMap<>();
    paths.forEach((path, operations) -> actual.put(path, new TreeSet<>(operations.keySet())));
    assertThat(actual).containsExactlyInAnyOrderEntriesOf(EXPECTED_OPERATIONS);
  }

  @Test
  void ログイン不要の4つ以外はCookie認証が必要で401を返す() throws Exception {
    String json = fetch("/v3/api-docs");
    Map<String, Map<String, Map<String, Object>>> paths = JsonPath.read(json, "$.paths");
    paths.forEach((path, operations) -> operations.forEach((method, operation) -> {
      @SuppressWarnings("unchecked")
      Map<String, Object> responses = (Map<String, Object>) operation.get("responses");
      if (PUBLIC_PATHS.contains(path)) {
        assertThat(operation.get("security")).as("%s %s", method, path).isEqualTo(List.of());
      } else {
        assertThat(operation).as("%s %s", method, path).doesNotContainKey("security");
        assertThat(responses).as("%s %s", method, path).containsKey("401");
      }
    }));
  }

  @Test
  void 閲覧数やリポストの項目とAPIがない() throws Exception {
    String json = fetch("/v3/api-docs");
    Map<String, Object> paths = JsonPath.read(json, "$.paths");
    assertThat(paths.keySet()).noneMatch(path -> FORBIDDEN_NAME.matcher(path).find());

    List<Map<String, Object>> properties = JsonPath.read(json, "$.components.schemas.*.properties");
    List<String> propertyNames = properties.stream().flatMap(p -> p.keySet().stream()).toList();
    assertThat(propertyNames).isNotEmpty()
        .noneMatch(name -> FORBIDDEN_NAME.matcher(name).find());
  }

  @Test
  void メールアドレスを含む応答は自分自身の情報だけ() throws Exception {
    String json = fetch("/v3/api-docs");
    Map<String, Map<String, Object>> schemas = JsonPath.read(json, "$.components.schemas");
    Set<String> withEmail = new TreeSet<>();
    schemas.forEach((name, schema) -> {
      Object properties = schema.get("properties");
      if (properties instanceof Map<?, ?> map && map.containsKey("email")) {
        withEmail.add(name);
      }
    });
    // 応答は MeResponse だけ. 残りの 2 つはリクエスト（登録・ログインの入力）
    assertThat(withEmail).containsExactlyInAnyOrder("MeResponse", "SignupRequest", "LoginRequest");
  }

  private String fetch(String path) throws Exception {
    return mockMvc.perform(get(path))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
  }
}
