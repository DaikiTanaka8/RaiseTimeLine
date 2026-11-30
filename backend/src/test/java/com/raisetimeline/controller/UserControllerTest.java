package com.raisetimeline.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.raisetimeline.IntegrationTestBase;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** F03 プロフィール表示・F04 プロフィール編集の受け入れ条件. */
class UserControllerTest extends IntegrationTestBase {

  private static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 12, 0);

  @Autowired
  private MockMvc mockMvc;

  private long alice;
  private long bob;

  @BeforeEach
  void setUp() {
    alice = insertUser("alice", "アリス");
    bob = insertUser("bob", "ボブ");
  }

  @Test
  void 他人のプロフィールを取得できemailは含まない() throws Exception {
    insertFollow(alice, bob, BASE);
    String json = mockMvc.perform(get("/api/users/bob").cookie(accessCookie(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.handle").value("bob"))
        .andExpect(jsonPath("$.displayName").value("ボブ"))
        .andExpect(jsonPath("$.bio").isEmpty())
        .andExpect(jsonPath("$.avatarUrl").isEmpty())
        .andExpect(jsonPath("$.followingCount").value(0))
        .andExpect(jsonPath("$.followerCount").value(1))
        .andExpect(jsonPath("$.followedByMe").value(true))
        .andExpect(jsonPath("$.createdAt").isNotEmpty())
        .andReturn().getResponse().getContentAsString();
    assertThat(json).doesNotContain("email").doesNotContain("@example.com")
        .doesNotContain("password");
  }

  @Test
  void 自分のプロフィールもemailを含まずフォロー済みはfalse() throws Exception {
    String json = mockMvc.perform(get("/api/users/alice").cookie(accessCookie(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.followedByMe").value(false))
        .andReturn().getResponse().getContentAsString();
    assertThat(json).doesNotContain("email");
  }

  @Test
  void handleは大文字小文字を区別しない() throws Exception {
    mockMvc.perform(get("/api/users/BOB").cookie(accessCookie(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.handle").value("bob"));
    mockMvc.perform(get("/api/users/Bob/posts").cookie(accessCookie(alice)))
        .andExpect(status().isOk());
  }

  @Test
  void 存在しないhandleは404で未ログインは401() throws Exception {
    mockMvc.perform(get("/api/users/nobody").cookie(accessCookie(alice)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("ユーザーが見つかりません"));
    mockMvc.perform(get("/api/users/nobody/posts").cookie(accessCookie(alice)))
        .andExpect(status().isNotFound());
    mockMvc.perform(get("/api/users/bob")).andExpect(status().isUnauthorized());
  }

  @Test
  void 投稿一覧はそのユーザーの投稿だけが新しい順に並ぶ() throws Exception {
    insertPost(bob, "ボブ1", BASE);
    insertPost(alice, "アリス", BASE.plusMinutes(1));
    insertPost(bob, "ボブ2", BASE.plusMinutes(2));

    mockMvc.perform(get("/api/users/bob/posts").cookie(accessCookie(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(2)))
        .andExpect(jsonPath("$.items[0].body").value("ボブ2"))
        .andExpect(jsonPath("$.items[1].body").value("ボブ1"))
        .andExpect(jsonPath("$.items[0].author.handle").value("bob"))
        .andExpect(jsonPath("$.nextCursor").isEmpty());
  }

  @Test
  void 投稿一覧は20件ずつ重複なく読み込める() throws Exception {
    for (int i = 0; i < 25; i++) {
      insertPost(bob, "投稿" + i, BASE.plusMinutes(i));
    }
    String first = mockMvc.perform(get("/api/users/bob/posts").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.items", hasSize(20)))
        .andExpect(jsonPath("$.items[0].body").value("投稿24"))
        .andExpect(jsonPath("$.newestCursor").isEmpty())
        .andReturn().getResponse().getContentAsString();
    String cursor = JsonPath.read(first, "$.nextCursor");

    mockMvc.perform(get("/api/users/bob/posts").param("cursor", cursor).cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.items", hasSize(5)))
        .andExpect(jsonPath("$.items[0].body").value("投稿4"))
        .andExpect(jsonPath("$.nextCursor").isEmpty());
  }

  @Test
  void 他人のいいねが投稿一覧のいいね数に反映される() throws Exception {
    long postId = insertPost(bob, "ボブの投稿", BASE);
    mockMvc.perform(post("/api/posts/" + postId + "/like")
        .cookie(accessCookie(alice)).contentType(MediaType.APPLICATION_JSON).content("{}"));

    mockMvc.perform(get("/api/users/bob/posts").cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.items[0].likeCount").value(1))
        .andExpect(jsonPath("$.items[0].likedByMe").value(false));
  }

  @Test
  void プロフィールを更新すると過去の投稿の表示名も変わる() throws Exception {
    insertPost(alice, "以前の投稿", BASE);

    updateMe(alice, "{\"displayName\":\"  新しいアリス \",\"bio\":\" よろしく\\r\\nお願いします \"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.handle").value("alice"))
        .andExpect(jsonPath("$.displayName").value("新しいアリス"))
        .andExpect(jsonPath("$.bio").value("よろしく\nお願いします"))
        .andExpect(jsonPath("$.email").doesNotExist());

    mockMvc.perform(get("/api/users/alice/posts").cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.items[0].author.displayName").value("新しいアリス"));
    mockMvc.perform(get("/api/auth/me").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.displayName").value("新しいアリス"));
  }

  @Test
  void 自己紹介を空にするとnullで保存される() throws Exception {
    updateMe(alice, "{\"displayName\":\"アリス\",\"bio\":\"自己紹介\"}");
    updateMe(alice, "{\"displayName\":\"アリス\",\"bio\":\"   \"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bio").isEmpty());
    assertThat(jdbcTemplate.queryForObject(
        "SELECT bio FROM users WHERE id = ?", String.class, alice)).isNull();
  }

  @Test
  void 表示名は1から30文字で自己紹介は160文字以内() throws Exception {
    updateMe(alice, "{\"displayName\":\"  \"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("displayName"));
    updateMe(alice, "{\"displayName\":\"" + "あ".repeat(31) + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("displayName"));
    updateMe(alice, "{\"displayName\":\"アリス\",\"bio\":\"" + "あ".repeat(161) + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("bio"));

    // 絵文字も 1 文字として数える
    updateMe(alice, "{\"displayName\":\"" + "😀".repeat(30) + "\",\"bio\":\""
        + "あ".repeat(160) + "\"}")
        .andExpect(status().isOk());
  }

  @Test
  void アイコンを設定するとプロフィールと投稿とログイン中の情報に署名付きURLで出る() throws Exception {
    String key = uploadImage(alice, "avatar");
    updateMe(alice, "{\"displayName\":\"アリス\",\"avatarKey\":\"" + key + "\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.avatarUrl", containsString(key)));
    assertThat(jdbcTemplate.queryForObject(
        "SELECT avatar_key FROM users WHERE id = ?", String.class, alice)).isEqualTo(key);

    mockMvc.perform(get("/api/users/alice").cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.avatarUrl", containsString(key)));
    mockMvc.perform(get("/api/auth/me").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.avatarUrl", containsString(key)));
    insertPost(alice, "投稿", BASE);
    mockMvc.perform(get("/api/users/alice/posts").cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.items[0].author.avatarUrl", containsString(key)));
  }

  @Test
  void アイコンを変更すると古いアイコンはS3からも消え省略すると変わらない() throws Exception {
    String oldKey = uploadImage(alice, "avatar");
    updateMe(alice, "{\"displayName\":\"アリス\",\"avatarKey\":\"" + oldKey + "\"}")
        .andExpect(status().isOk());
    String newKey = uploadImage(alice, "avatar");

    updateMe(alice, "{\"displayName\":\"アリス\",\"avatarKey\":\"" + newKey + "\"}")
        .andExpect(status().isOk());
    assertThat(existsInS3(oldKey)).isFalse();
    assertThat(existsInS3(newKey)).isTrue();
    assertThat(jdbcTemplate.queryForList("SELECT image_key FROM uploads", String.class))
        .containsExactly(newKey);

    // 同じキーを指定し直しても、省略しても消えない
    updateMe(alice, "{\"displayName\":\"アリス\",\"avatarKey\":\"" + newKey + "\"}")
        .andExpect(status().isOk());
    updateMe(alice, "{\"displayName\":\"アリス2\"}").andExpect(status().isOk());
    assertThat(existsInS3(newKey)).isTrue();
    assertThat(jdbcTemplate.queryForObject(
        "SELECT avatar_key FROM users WHERE id = ?", String.class, alice)).isEqualTo(newKey);
  }

  @Test
  void 既定のアイコンに戻すと古いアイコンはS3からも消える() throws Exception {
    String key = uploadImage(alice, "avatar");
    updateMe(alice, "{\"displayName\":\"アリス\",\"avatarKey\":\"" + key + "\"}");

    updateMe(alice, "{\"displayName\":\"アリス\",\"removeAvatar\":true}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.avatarUrl").isEmpty());
    assertThat(jdbcTemplate.queryForObject(
        "SELECT avatar_key FROM users WHERE id = ?", String.class, alice)).isNull();
    assertThat(existsInS3(key)).isFalse();

    // 未設定のまま戻しても 200
    updateMe(alice, "{\"displayName\":\"アリス\",\"removeAvatar\":true}")
        .andExpect(status().isOk());
  }

  @Test
  void 他人や投稿用や存在しない画像キーと既定に戻すとの同時指定は400で変わらない() throws Exception {
    String bobsAvatar = uploadImage(bob, "avatar");
    String postImage = uploadImage(alice, "post");
    String mine = uploadImage(alice, "avatar");
    for (String json : new String[] {
        "{\"displayName\":\"アリス\",\"avatarKey\":\"" + bobsAvatar + "\"}",
        "{\"displayName\":\"アリス\",\"avatarKey\":\"" + postImage + "\"}",
        "{\"displayName\":\"アリス\",\"avatarKey\":\"avatars/1/none.png\"}",
        "{\"displayName\":\"アリス\",\"avatarKey\":\"" + mine + "\",\"removeAvatar\":true}"}) {
      updateMe(alice, json)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.fieldErrors[0].field").value("avatarKey"))
          .andExpect(jsonPath("$.fieldErrors[0].message").value("画像が不正です"));
    }
    assertThat(jdbcTemplate.queryForObject(
        "SELECT avatar_key FROM users WHERE id = ?", String.class, alice)).isNull();
  }

  @Test
  void 未ログインの更新は401でJSON以外は415() throws Exception {
    mockMvc.perform(put("/api/users/me")
            .contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"x\"}"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(put("/api/users/me").cookie(accessCookie(alice))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED).content("displayName=x"))
        .andExpect(status().isUnsupportedMediaType());
    assertThat(jdbcTemplate.queryForObject(
        "SELECT display_name FROM users WHERE id = ?", String.class, alice)).isEqualTo("アリス");
  }

  private ResultActions updateMe(long userId, String json) throws Exception {
    return mockMvc.perform(put("/api/users/me")
        .cookie(accessCookie(userId))
        .contentType(MediaType.APPLICATION_JSON)
        .content(json));
  }
}
