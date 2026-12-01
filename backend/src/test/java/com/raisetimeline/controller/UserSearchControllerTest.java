package com.raisetimeline.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.raisetimeline.IntegrationTestBase;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** F15 ユーザー検索の受け入れ条件. */
class UserSearchControllerTest extends IntegrationTestBase {

  private static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 12, 0);

  @Autowired
  private MockMvc mockMvc;

  /** 検索するユーザー（自分）. */
  private long viewer;

  @BeforeEach
  void setUp() {
    viewer = insertUserAt("viewer", "閲覧者", BASE.minusDays(1));
  }

  @Test
  void handleの前方一致が上位でその他の一致が後に続く() throws Exception {
    insertUserAt("tanaka", "田中", BASE);
    insertUserAt("tanabe", "田辺", BASE.plusMinutes(1));
    insertUserAt("kotan", "小丹", BASE.plusMinutes(2));
    insertUserAt("taro99", "Tanaka Taro", BASE.plusMinutes(3));
    insertUserAt("hanako", "たなか", BASE.plusMinutes(4));

    // 前方一致（新しい順）→ handle または表示名に含む（新しい順）. 「たなか」は英字の tan を含まない
    search("tan")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[*].handle", contains("tanabe", "tanaka", "taro99", "kotan")))
        .andExpect(jsonPath("$.nextCursor").isEmpty());
  }

  @Test
  void 先頭のアットマークを無視し大文字小文字を区別せず完全一致が先頭() throws Exception {
    insertUserAt("tanaka", "田中", BASE);
    insertUserAt("tanaka_2", "田中2", BASE.plusMinutes(1));
    insertUserAt("taro99", "Tanaka Taro", BASE.plusMinutes(2));

    search("  @TANAKA ")
        .andExpect(jsonPath("$.items[*].handle", contains("tanaka", "tanaka_2", "taro99")));
  }

  @Test
  void 表示名の日本語でも部分一致で検索できる() throws Exception {
    insertUserAt("hanako", "たなか花子", BASE);
    insertUserAt("tanaka", "田中", BASE.plusMinutes(1));

    search("なか花")
        .andExpect(jsonPath("$.items[*].handle", contains("hanako")));
  }

  @Test
  void パーセントとアンダースコアはワイルドカードとして働かない() throws Exception {
    insertUserAt("a_b", "エービー", BASE);
    insertUserAt("axb", "エーエックスビー", BASE.plusMinutes(1));
    insertUserAt("pct", "50%off", BASE.plusMinutes(2));
    insertUserAt("plain", "普通", BASE.plusMinutes(3));

    search("_").andExpect(jsonPath("$.items[*].handle", contains("a_b")));
    search("a_b").andExpect(jsonPath("$.items[*].handle", contains("a_b")));
    search("%").andExpect(jsonPath("$.items[*].handle", contains("pct")));
    search("\\").andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void メールアドレスは検索対象にならず応答にも含まれない() throws Exception {
    insertUserAt("tanaka", "田中", BASE);

    // insertUser のメールは handle@example.com
    search("example").andExpect(jsonPath("$.items", hasSize(0)));
    search("tanaka@example.com").andExpect(jsonPath("$.items", hasSize(0)));
    search("tanaka")
        .andExpect(jsonPath("$.items", hasSize(1)))
        .andExpect(jsonPath("$.items[0].email").doesNotExist());
  }

  @Test
  void フォロー済みのユーザーはフォロー中として返りフォロワー数も含む() throws Exception {
    long tanaka = insertUserAt("tanaka", "田中", BASE);
    insertUserAt("tanabe", "田辺", BASE.plusMinutes(1));
    insertFollow(viewer, tanaka, BASE.plusHours(1));

    search("tana")
        .andExpect(jsonPath("$.items[*].handle", contains("tanabe", "tanaka")))
        .andExpect(jsonPath("$.items[0].followedByMe").value(false))
        .andExpect(jsonPath("$.items[1].followedByMe").value(true))
        .andExpect(jsonPath("$.items[1].followerCount").value(1));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", "@"})
  void 検索語が空なら自分以外を登録日時の新しい順に返す(String q) throws Exception {
    insertUserAt("old", "古株", BASE);
    insertUserAt("newer", "新人", BASE.plusDays(1));
    insertUserAt("middle", "中堅", BASE.plusHours(1));

    search(q).andExpect(jsonPath("$.items[*].handle", contains("newer", "middle", "old")));
  }

  @Test
  void 検索語を省略しても新しく参加したユーザーを返す() throws Exception {
    insertUserAt("old", "古株", BASE);
    insertUserAt("newer", "新人", BASE.plusDays(1));

    mockMvc.perform(get("/api/users/search").cookie(accessCookie(viewer)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[*].handle", contains("newer", "old")));
  }

  @Test
  void 自分のhandleで検索しても自分は含まれない() throws Exception {
    insertUserAt("viewer2", "別人", BASE);

    search("viewer").andExpect(jsonPath("$.items[*].handle", contains("viewer2")));
    search("閲覧者").andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void 二十五件ヒットすると二十件と五件に重複なく分かれ順位の境目もまたげる() throws Exception {
    // 完全一致 1 件 + 前方一致 19 件で 1 ページ目が埋まり、2 ページ目はその他の一致 5 件から始まる.
    // 前方一致は全員同時刻にして、同時刻は id の降順になることも確認する
    List<String> expected = new ArrayList<>();
    insertUserAt("abc", "完全一致", BASE);
    expected.add("abc");
    List<String> prefix = new ArrayList<>();
    for (int i = 0; i < 19; i++) {
      String handle = "abc%02d".formatted(i);
      insertUserAt(handle, "前方" + i, BASE);
      prefix.addFirst(handle);
    }
    expected.addAll(prefix);
    List<String> others = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      String handle = "xabc" + i;
      insertUserAt(handle, "その他" + i, BASE.plusMinutes(i));
      others.addFirst(handle);
    }
    expected.addAll(others);

    String first = search("abc")
        .andExpect(jsonPath("$.items", hasSize(20)))
        .andReturn().getResponse().getContentAsString();
    String cursor = JsonPath.read(first, "$.nextCursor");
    assertThat(cursor).isNotNull();

    String second = mockMvc.perform(get("/api/users/search")
            .param("q", "abc").param("cursor", cursor).cookie(accessCookie(viewer)))
        .andExpect(jsonPath("$.items", hasSize(5)))
        .andExpect(jsonPath("$.nextCursor").isEmpty())
        .andReturn().getResponse().getContentAsString();

    List<String> handles = new ArrayList<>(JsonPath.read(first, "$.items[*].handle"));
    handles.addAll(JsonPath.read(second, "$.items[*].handle"));
    assertThat(handles).containsExactlyElementsOf(expected);
  }

  @Test
  void 検索語が空でも二十件ずつ読み込める() throws Exception {
    for (int i = 0; i < 25; i++) {
      insertUserAt("user" + i, "ユーザー" + i, BASE.plusMinutes(i / 2));
    }

    String first = search("")
        .andExpect(jsonPath("$.items", hasSize(20)))
        .andExpect(jsonPath("$.items[0].handle").value("user24"))
        .andReturn().getResponse().getContentAsString();
    String cursor = JsonPath.read(first, "$.nextCursor");

    // 自分（viewer）は含まないので残りは 5 件
    mockMvc.perform(get("/api/users/search").param("cursor", cursor).cookie(accessCookie(viewer)))
        .andExpect(jsonPath("$.items", hasSize(5)))
        .andExpect(jsonPath("$.items[4].handle").value("user0"))
        .andExpect(jsonPath("$.nextCursor").isEmpty());
  }

  @Test
  void 検索語が51文字以上なら400で50文字までは検索できる() throws Exception {
    search("あ".repeat(51))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.fieldErrors[0].field").value("q"))
        .andExpect(jsonPath("$.fieldErrors[0].message").value("50文字以内で入力してください"));

    search("あ".repeat(50)).andExpect(status().isOk());
    // 先頭の @ と前後の空白は数えない
    search(" @" + "あ".repeat(50) + " ").andExpect(status().isOk());
    // 絵文字（サロゲートペア）も 1 文字として数える
    search("😀".repeat(50)).andExpect(status().isOk());
  }

  @Test
  void 不正なカーソルは400() throws Exception {
    mockMvc.perform(get("/api/users/search").param("q", "a").param("cursor", "!!!")
            .cookie(accessCookie(viewer)))
        .andExpect(status().isBadRequest());
  }

  @Test
  void 未ログインは401() throws Exception {
    mockMvc.perform(get("/api/users/search").param("q", "a"))
        .andExpect(status().isUnauthorized());
  }

  private ResultActions search(String q) throws Exception {
    return mockMvc.perform(get("/api/users/search").param("q", q).cookie(accessCookie(viewer)));
  }

  /** 登録日時を指定してユーザーを登録する（並び順を確実にするため）. */
  private long insertUserAt(String handle, String displayName, LocalDateTime createdAt) {
    long id = insertUser(handle, displayName);
    jdbcTemplate.update("UPDATE users SET created_at = ? WHERE id = ?",
        Timestamp.valueOf(createdAt), id);
    return id;
  }
}
