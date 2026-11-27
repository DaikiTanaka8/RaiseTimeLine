package com.raisetimeline.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.raisetimeline.IntegrationTestBase;
import jakarta.servlet.http.Cookie;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** F01 ユーザー登録・F02 ログイン／ログアウトの受け入れ条件. */
class AuthControllerTest extends IntegrationTestBase {

  private static final String COOKIE_NAME = "access_token";
  private static final Pattern TOKEN = Pattern.compile(COOKIE_NAME + "=([^;]*)");
  private static final String INVALID_CREDENTIALS = "メールアドレスまたはパスワードが違います";

  @Autowired
  private MockMvc mockMvc;

  // ---- F01 ユーザー登録 ----

  @Test
  void 登録に成功すると201とHttpOnlyのログインCookieと自分の情報が返る() throws Exception {
    signup("taro@example.com", "password1", "Taro", "  太郎  ")
        .andExpect(status().isCreated())
        .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.allOf(
            org.hamcrest.Matchers.containsString(COOKIE_NAME + "="),
            org.hamcrest.Matchers.containsString("HttpOnly"),
            org.hamcrest.Matchers.containsString("SameSite=Lax"),
            org.hamcrest.Matchers.containsString("Path=/"))))
        .andExpect(jsonPath("$.handle").value("Taro"))
        .andExpect(jsonPath("$.displayName").value("太郎"))
        .andExpect(jsonPath("$.email").value("taro@example.com"))
        .andExpect(jsonPath("$.avatarUrl").value(nullValue()))
        .andExpect(jsonPath("$.passwordHash").doesNotExist())
        .andExpect(jsonPath("$.id").doesNotExist());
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
    String token = tokenFrom(signup("taro@example.com", "password1", "taro", "太郎")
        .andExpect(status().isCreated()).andReturn());

    mockMvc.perform(get("/api/auth/me").cookie(new Cookie(COOKIE_NAME, token)))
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
            org.hamcrest.Matchers.containsInAnyOrder("email", "password", "handle", "displayName")));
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

  // ---- F02 ログイン／ログアウト ----

  @Test
  void 正しい情報でログインすると200とログインCookieが返る() throws Exception {
    signup("taro@example.com", "password1", "taro", "太郎").andExpect(status().isCreated());

    login("Taro@Example.com", "password1")
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.SET_COOKIE,
            org.hamcrest.Matchers.containsString("HttpOnly")))
        .andExpect(jsonPath("$.email").value("taro@example.com"));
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
    String token = tokenFrom(signup("taro@example.com", "password1", "taro", "太郎").andReturn());
    String tampered = token.substring(0, token.length() - 2)
        + (token.endsWith("AA") ? "BB" : "AA");

    mockMvc.perform(get("/api/auth/me").cookie(new Cookie(COOKIE_NAME, tampered)))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void 存在しないユーザーのトークンでmeを呼ぶと401() throws Exception {
    String token = tokenFrom(signup("taro@example.com", "password1", "taro", "太郎").andReturn());
    jdbcTemplate.execute("DELETE FROM users");

    mockMvc.perform(get("/api/auth/me").cookie(new Cookie(COOKIE_NAME, token)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  void ログアウトするとCookieを消す応答が返り_以降Cookieなしのmeは401() throws Exception {
    String token = tokenFrom(signup("taro@example.com", "password1", "taro", "太郎").andReturn());

    MvcResult result = mockMvc.perform(post("/api/auth/logout")
            .cookie(new Cookie(COOKIE_NAME, token)))
        .andExpect(status().isNoContent())
        .andExpect(header().string(HttpHeaders.SET_COOKIE,
            org.hamcrest.Matchers.containsString("Max-Age=0")))
        .andReturn();
    assertThat(tokenFrom(result)).isEmpty();

    mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
  }

  @Test
  void 未ログインでのログアウトは401() throws Exception {
    mockMvc.perform(post("/api/auth/logout")).andExpect(status().isUnauthorized());
  }

  @Test
  void 仮画面はログインなしで取得できる() throws Exception {
    mockMvc.perform(get("/login.html")).andExpect(status().isOk());
    mockMvc.perform(get("/home.html")).andExpect(status().isOk());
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

  private static String tokenFrom(MvcResult result) {
    String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
    assertThat(setCookie).isNotNull();
    Matcher m = TOKEN.matcher(setCookie);
    assertThat(m.find()).isTrue();
    return m.group(1);
  }
}
