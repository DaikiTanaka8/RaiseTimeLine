package com.raisetimeline.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.raisetimeline.IntegrationTestBase;
import com.raisetimeline.service.RefreshTokenService;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** F01 ユーザー登録・F02 ログイン／再発行／ログアウトの受け入れ条件. */
class AuthControllerTest extends IntegrationTestBase {

  private static final String ACCESS = "access_token";
  private static final String REFRESH = "refresh_token";
  private static final String INVALID_CREDENTIALS = "メールアドレスまたはパスワードが違います";

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private RefreshTokenService refreshTokenService;

  // ---- F01 ユーザー登録 ----

  @Test
  void 登録に成功すると201とHttpOnlyの2つのログインCookieと自分の情報が返る() throws Exception {
    MvcResult result = signup("taro@example.com", "password1", "Taro", "  太郎  ")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.handle").value("Taro"))
        .andExpect(jsonPath("$.displayName").value("太郎"))
        .andExpect(jsonPath("$.email").value("taro@example.com"))
        .andExpect(jsonPath("$.avatarUrl").value(nullValue()))
        .andExpect(jsonPath("$.passwordHash").doesNotExist())
        .andExpect(jsonPath("$.id").doesNotExist())
        .andReturn();

    assertThat(setCookie(result, ACCESS))
        .contains("HttpOnly", "SameSite=Lax", "Path=/;", "Max-Age=900");
    assertThat(setCookie(result, REFRESH))
        .contains("HttpOnly", "SameSite=Strict", "Path=/api/auth", "Max-Age=604800");
  }

  @Test
  void パスワードはBCryptハッシュで保存されemailは小文字で保存される() throws Exception {
    signup("Taro@Example.COM", "password1", "taro", "太郎").andExpect(status().isCreated());

    var row = jdbcTemplate.queryForMap("SELECT email, password_hash FROM users");
    assertThat(row.get("email")).isEqualTo("taro@example.com");
    assertThat((String) row.get("password_hash")).startsWith("$2").isNotEqualTo("password1");
  }

  @Test
  void 登録したCookieでそのままmeを呼べる() throws Exception {
    String token = cookieValue(signup("taro@example.com", "password1", "taro", "太郎")
        .andExpect(status().isCreated()).andReturn(), ACCESS);

    mockMvc.perform(get("/api/auth/me").cookie(new Cookie(ACCESS, token)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.handle").value("taro"));
  }

  @Test
  void 登録済みのメールアドレスは409() throws Exception {
    signup("taro@example.com", "password1", "taro", "太郎").andExpect(status().isCreated());

    signup("TARO@example.com", "password1", "jiro", "次郎")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"))
        .andExpect(jsonPath("$.message").value("このメールアドレスは既に登録されています"))
        .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
  }

  @Test
  void handleは大文字小文字を区別せず重複すると409() throws Exception {
    signup("taro@example.com", "password1", "Taro", "太郎").andExpect(status().isCreated());

    signup("other@example.com", "password1", "taro", "別の太郎")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("HANDLE_TAKEN"))
        .andExpect(jsonPath("$.message").value("このIDは既に使われています"))
        .andExpect(jsonPath("$.fieldErrors[0].field").value("handle"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"search", "SEARCH", "Search"})
  void 予約語のhandleは大文字小文字を問わず400(String handle) throws Exception {
    // GET /users/search（ユーザー検索）とプロフィール取得が重ならないようにする（F15）
    signup("taro@example.com", "password1", handle, "太郎")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.fieldErrors[0].field").value("handle"))
        .andExpect(jsonPath("$.fieldErrors[0].message").value("このIDは使用できません"));
  }

  @Test
  void メールとhandleの両方が重複すると両方の項目エラーを返す() throws Exception {
    signup("taro@example.com", "password1", "taro", "太郎").andExpect(status().isCreated());

    signup("taro@example.com", "password1", "TARO", "太郎")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("DUPLICATE"))
        .andExpect(jsonPath("$.fieldErrors", hasSize(2)));
  }

  @Test
  void 入力が不正なら400で項目ごとのエラーを返す() throws Exception {
    signup("not-an-email", "password", "ab", "x".repeat(31))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.fieldErrors", hasSize(4)))
        .andExpect(jsonPath("$.fieldErrors[*].field",
            containsInAnyOrder("email", "password", "handle", "displayName")));
  }

  @Test
  void 表示名は絵文字も1文字と数え_30文字まで登録でき31文字は400() throws Exception {
    signup("taro@example.com", "password1", "taro", "😀".repeat(30))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.displayName").value("😀".repeat(30)));

    signup("jiro@example.com", "password1", "jiro", "😀".repeat(31))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("displayName"))
        .andExpect(jsonPath("$.fieldErrors[0].message").value("表示名は30文字以内で入力してください"));
  }

  @Test
  void 未入力の項目は必須エラーを1つだけ返す() throws Exception {
    signup("", "", "", "   ")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors", hasSize(4)))
        .andExpect(jsonPath("$.fieldErrors[*].message", hasItem("パスワードを入力してください")))
        .andExpect(jsonPath("$.fieldErrors[*].message", hasItem("表示名を入力してください")));
  }

  @Test
  void パスワードに数字がない_または全角文字を含むと400() throws Exception {
    signup("taro@example.com", "passwordonly", "taro", "太郎")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
    signup("taro@example.com", "パスワード12345ab", "taro", "太郎")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
  }

  @Test
  void JSONでないリクエストは415() throws Exception {
    mockMvc.perform(post("/api/auth/signup")
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .param("email", "taro@example.com"))
        .andExpect(status().isUnsupportedMediaType());
  }

  // ---- F02 ログイン ----

  @Test
  void 正しい情報でログインすると200と2つのログインCookieが返る() throws Exception {
    signup("taro@example.com", "password1", "taro", "太郎").andExpect(status().isCreated());

    MvcResult result = login("Taro@Example.com", "password1")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("taro@example.com"))
        .andReturn();

    assertThat(setCookie(result, ACCESS)).contains("HttpOnly");
    assertThat(setCookie(result, REFRESH)).contains("HttpOnly");
  }

  @Test
  void パスワード違いとメール未登録は同じ401メッセージ() throws Exception {
    signup("taro@example.com", "password1", "taro", "太郎").andExpect(status().isCreated());

    login("taro@example.com", "wrongpass1")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
        .andExpect(jsonPath("$.message").value(INVALID_CREDENTIALS))
        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    login("nobody@example.com", "password1")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
        .andExpect(jsonPath("$.message").value(INVALID_CREDENTIALS));
  }

  @Test
  void 長すぎるパスワードでのログインは500ではなく401() throws Exception {
    signup("taro@example.com", "password1", "taro", "太郎").andExpect(status().isCreated());

    login("taro@example.com", "a1".repeat(50)).andExpect(status().isUnauthorized());
  }

  @Test
  void ログインの入力が空なら400() throws Exception {
    login("", "")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors", hasSize(2)));
  }

  @Test
  void Cookieなしでmeを呼ぶと401() throws Exception {
    mockMvc.perform(get("/api/auth/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  void 改ざんしたトークンでmeを呼ぶと401() throws Exception {
    String token = cookieValue(
        signup("taro@example.com", "password1", "taro", "太郎").andReturn(), ACCESS);
    String tampered = token.substring(0, token.length() - 2)
        + (token.endsWith("AA") ? "BB" : "AA");

    mockMvc.perform(get("/api/auth/me").cookie(new Cookie(ACCESS, tampered)))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void 存在しないユーザーのトークンでmeを呼ぶと401() throws Exception {
    String token = cookieValue(
        signup("taro@example.com", "password1", "taro", "太郎").andReturn(), ACCESS);
    jdbcTemplate.execute("DELETE FROM users");

    mockMvc.perform(get("/api/auth/me").cookie(new Cookie(ACCESS, token)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  void リフレッシュトークンはDBにハッシュだけが保存される() throws Exception {
    String refresh = cookieValue(
        signup("taro@example.com", "password1", "taro", "太郎").andReturn(), REFRESH);

    List<String> hashes =
        jdbcTemplate.queryForList("SELECT token_hash FROM refresh_tokens", String.class);
    assertThat(hashes).hasSize(1);
    assertThat(hashes.getFirst()).hasSize(64).matches("[0-9a-f]+").isNotEqualTo(refresh);
  }

  // ---- F02 再発行 ----

  @Test
  void リフレッシュトークンで再発行すると204と新しい2つのCookieが返り新しいアクセストークンでmeを呼べる()
      throws Exception {
    MvcResult signedUp = signup("taro@example.com", "password1", "taro", "太郎").andReturn();
    String oldRefresh = cookieValue(signedUp, REFRESH);

    MvcResult refreshed = refresh(oldRefresh).andExpect(status().isNoContent()).andReturn();
    String newAccess = cookieValue(refreshed, ACCESS);
    String newRefresh = cookieValue(refreshed, REFRESH);

    assertThat(newAccess).isNotEmpty();
    assertThat(newRefresh).isNotEmpty().isNotEqualTo(oldRefresh);
    assertThat(setCookie(refreshed, REFRESH)).contains("Path=/api/auth", "HttpOnly");
    mockMvc.perform(get("/api/auth/me").cookie(new Cookie(ACCESS, newAccess)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.handle").value("taro"));
    assertThat(countRefreshTokens()).isEqualTo(1);
  }

  @Test
  void 一度使ったリフレッシュトークンはもう使えない() throws Exception {
    String oldRefresh = cookieValue(
        signup("taro@example.com", "password1", "taro", "太郎").andReturn(), REFRESH);
    String newRefresh = cookieValue(
        refresh(oldRefresh).andExpect(status().isNoContent()).andReturn(), REFRESH);

    refresh(oldRefresh).andExpect(status().isUnauthorized());
    // 新しいほうは使える
    refresh(newRefresh).andExpect(status().isNoContent());
  }

  @Test
  void リフレッシュトークンがない_または不正なら401でCookieは変更しない() throws Exception {
    mockMvc.perform(post("/api/auth/refresh")
            .contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

    // 複数タブで同時に再発行したとき、負けた側の応答が勝った側の新しい Cookie を消さないこと
    refresh("not-a-valid-token")
        .andExpect(status().isUnauthorized())
        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
  }

  @Test
  void 期限切れのリフレッシュトークンは401() throws Exception {
    String refresh = cookieValue(
        signup("taro@example.com", "password1", "taro", "太郎").andReturn(), REFRESH);
    jdbcTemplate.update("UPDATE refresh_tokens SET expires_at = expires_at - INTERVAL '8 days'");

    refresh(refresh).andExpect(status().isUnauthorized());
  }

  @Test
  void 定期処理で期限切れのリフレッシュトークンだけを削除する() throws Exception {
    signup("taro@example.com", "password1", "taro", "太郎").andExpect(status().isCreated());
    jdbcTemplate.update("UPDATE refresh_tokens SET expires_at = expires_at - INTERVAL '8 days'");
    String valid = cookieValue(signup("jiro@example.com", "password1", "jiro", "次郎")
        .andExpect(status().isCreated()).andReturn(), REFRESH);

    assertThat(refreshTokenService.deleteExpired()).isEqualTo(1);

    assertThat(countRefreshTokens()).isEqualTo(1);
    refresh(valid).andExpect(status().isNoContent());
  }

  // ---- F02 ログアウト ----

  @Test
  void ログアウトすると両方のCookieを消しリフレッシュトークンも失効する() throws Exception {
    MvcResult signedUp = signup("taro@example.com", "password1", "taro", "太郎").andReturn();
    String access = cookieValue(signedUp, ACCESS);
    String refresh = cookieValue(signedUp, REFRESH);

    MvcResult result = mockMvc.perform(post("/api/auth/logout")
            .contentType(MediaType.APPLICATION_JSON).content("{}")
            .cookie(new Cookie(ACCESS, access), new Cookie(REFRESH, refresh)))
        .andExpect(status().isNoContent())
        .andReturn();
    assertThat(cookieValue(result, ACCESS)).isEmpty();
    assertThat(setCookie(result, ACCESS)).contains("Max-Age=0");
    assertThat(setCookie(result, REFRESH)).contains("Max-Age=0", "Path=/api/auth");

    assertThat(countRefreshTokens()).isZero();
    refresh(refresh).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
  }

  @Test
  void 未ログインでのログアウトも204() throws Exception {
    mockMvc.perform(post("/api/auth/logout")
            .contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isNoContent());
  }

  @Test
  void 再発行とログアウトはJSON以外だと415でCookieもトークンも変わらない_強制ログアウト対策()
      throws Exception {
    MvcResult signedUp = signup("taro@example.com", "password1", "taro", "太郎").andReturn();
    String refresh = cookieValue(signedUp, REFRESH);

    // 他サイトのフォーム（application/x-www-form-urlencoded）から送られた場合を想定
    for (String path : List.of("/api/auth/refresh", "/api/auth/logout")) {
      mockMvc.perform(post(path)
              .contentType(MediaType.APPLICATION_FORM_URLENCODED)
              .cookie(new Cookie(REFRESH, refresh)))
          .andExpect(status().isUnsupportedMediaType())
          .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    assertThat(countRefreshTokens()).isEqualTo(1);
    refresh(refresh).andExpect(status().isNoContent());
  }

  // ---- ヘルパー ----

  private ResultActions signup(String email, String password, String handle, String displayName)
      throws Exception {
    String json = """
        {"email":"%s","password":"%s","handle":"%s","displayName":"%s"}
        """.formatted(email, password, handle, displayName);
    return mockMvc.perform(post("/api/auth/signup")
        .contentType(MediaType.APPLICATION_JSON)
        .content(json));
  }

  private ResultActions login(String email, String password) throws Exception {
    String json = """
        {"email":"%s","password":"%s"}
        """.formatted(email, password);
    return mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content(json));
  }

  private ResultActions refresh(String refreshToken) throws Exception {
    return mockMvc.perform(post("/api/auth/refresh")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{}")
        .cookie(new Cookie(REFRESH, refreshToken)));
  }

  private int countRefreshTokens() {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM refresh_tokens", Integer.class);
  }

  /** 指定した名前の Set-Cookie ヘッダー全体. */
  private static String setCookie(MvcResult result, String name) {
    return result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
        .filter(h -> h.startsWith(name + "="))
        .findFirst()
        .orElseThrow(() -> new AssertionError(name + " の Set-Cookie がない"));
  }

  /** 指定した名前の Cookie の値. */
  private static String cookieValue(MvcResult result, String name) {
    String header = setCookie(result, name);
    int end = header.indexOf(';');
    return header.substring(name.length() + 1, end < 0 ? header.length() : end);
  }
}
