package com.raisetimeline.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.raisetimeline.IntegrationTestBase;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** F05 投稿作成・F06 投稿編集削除・F07 タイムライン（新着件数を含む）・F08 投稿詳細の受け入れ条件. */
class PostControllerTest extends IntegrationTestBase {

  private static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 12, 0);

  @Autowired
  private MockMvc mockMvc;

  private long alice;
  private long bob;
  private long carol;

  @BeforeEach
  void createUsers() {
    alice = insertUser("alice", "アリス");
    bob = insertUser("bob", "ボブ");
    carol = insertUser("carol", "キャロル");
  }

  // ---- F05 投稿作成 ----

  @Test
  void 本文のみで投稿すると201でいいね数とコメント数は0で閲覧数の項目はない() throws Exception {
    createPost(alice, "{\"body\":\"  はじめての投稿\\nよろしく  \"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(notNullValue()))
        .andExpect(jsonPath("$.body").value("はじめての投稿\nよろしく"))
        .andExpect(jsonPath("$.images", hasSize(0)))
        .andExpect(jsonPath("$.author.handle").value("alice"))
        .andExpect(jsonPath("$.author.displayName").value("アリス"))
        .andExpect(jsonPath("$.author.avatarUrl").value(nullValue()))
        .andExpect(jsonPath("$.author.email").doesNotExist())
        .andExpect(jsonPath("$.createdAt").value(notNullValue()))
        .andExpect(jsonPath("$.edited").value(false))
        .andExpect(jsonPath("$.likeCount").value(0))
        .andExpect(jsonPath("$.commentCount").value(0))
        .andExpect(jsonPath("$.likedByMe").value(false))
        .andExpect(jsonPath("$.viewCount").doesNotExist())
        .andExpect(jsonPath("$.impressions").doesNotExist());

    assertThat(jdbcTemplate.queryForObject("SELECT user_id FROM posts", Long.class))
        .isEqualTo(alice);
  }

  @Test
  void 改行はCRLFでも1文字として保存される() throws Exception {
    createPost(alice, "{\"body\":\"a\\r\\nb\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.body").value("a\nb"));
  }

  @Test
  void 絵文字を含めて280文字ちょうどは投稿でき281文字は400() throws Exception {
    String body280 = "😀".repeat(140) + "あ".repeat(140);
    createPost(alice, "{\"body\":\"" + body280 + "\"}").andExpect(status().isCreated());

    createPost(alice, "{\"body\":\"" + body280 + "い\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.fieldErrors[0].field").value("body"))
        .andExpect(jsonPath("$.fieldErrors[0].message").value("280文字以内で入力してください"));
  }

  @Test
  void 本文が空白だけで画像もなければ400() throws Exception {
    for (String json : List.of("{\"body\":\"  \\n \"}", "{}", "{\"body\":null,\"imageKeys\":[]}")) {
      createPost(alice, json)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.fieldErrors[0].field").value("body"))
          .andExpect(jsonPath("$.fieldErrors[0].message").value("本文か画像を入力してください"));
    }
    assertThat(countPosts()).isZero();
  }

  @Test
  void 本文なしで画像だけの投稿ができ画像は指定した順に署名付きURLで返る() throws Exception {
    List<String> keys = List.of(
        uploadImage(alice, "post"), uploadImage(alice, "post"),
        uploadImage(alice, "post"), uploadImage(alice, "post"));
    createPost(alice, "{\"imageKeys\":" + jsonArray(keys) + "}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.body").value(""))
        .andExpect(jsonPath("$.images", hasSize(4)))
        .andExpect(jsonPath("$.images[*].sortOrder", contains(0, 1, 2, 3)))
        .andExpect(jsonPath("$.images[0].url", containsString(keys.get(0))))
        .andExpect(jsonPath("$.images[3].url", containsString(keys.get(3))))
        .andExpect(jsonPath("$.images[0].url", containsString("X-Amz-Signature=")))
        .andExpect(jsonPath("$.images[0].url", containsString("X-Amz-Expires=3600")));

    assertThat(jdbcTemplate.queryForList(
        "SELECT image_key FROM post_images ORDER BY sort_order", String.class))
        .containsExactlyElementsOf(keys);
  }

  @Test
  void 画像が5枚以上は枚数エラーで重複は400() throws Exception {
    List<String> five = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      five.add(uploadImage(alice, "post"));
    }
    createPost(alice, "{\"imageKeys\":" + jsonArray(five) + "}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("imageKeys"))
        .andExpect(jsonPath("$.fieldErrors[0].message").value("画像は4枚までです"));

    String key = five.getFirst();
    createPost(alice, "{\"imageKeys\":" + jsonArray(List.of(key, key)) + "}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].message").value("画像が不正です"));
    assertThat(countPosts()).isZero();
  }

  @Test
  void 他人やアイコン用や存在しないや使用済みの画像キーは400で投稿されない() throws Exception {
    String bobsImage = uploadImage(bob, "post");
    String avatar = uploadImage(alice, "avatar");
    String used = uploadImage(alice, "post");
    createPost(alice, "{\"imageKeys\":" + jsonArray(List.of(used)) + "}")
        .andExpect(status().isCreated());

    String mine = uploadImage(alice, "post");
    for (String invalid : List.of(bobsImage, avatar, "posts/2026/11/none.png", used)) {
      createPost(alice, "{\"body\":\"画像つき\",\"imageKeys\":"
          + jsonArray(List.of(mine, invalid)) + "}")
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.fieldErrors[0].field").value("imageKeys"))
          .andExpect(jsonPath("$.fieldErrors[0].message").value("画像が不正です"));
    }
    assertThat(countPosts()).isEqualTo(1);
    assertThat(jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM post_images", Integer.class)).isEqualTo(1);
  }

  @Test
  void 未ログインの投稿は401でJSON以外は415() throws Exception {
    mockMvc.perform(post("/api/posts")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"body\":\"hello\"}"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(post("/api/posts")
            .cookie(accessCookie(alice))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .content("body=hello"))
        .andExpect(status().isUnsupportedMediaType());
    assertThat(countPosts()).isZero();
  }

  @Test
  void 投稿者はリクエストの内容ではなくログイン中のユーザーになる() throws Exception {
    createPost(alice, "{\"body\":\"なりすまし\",\"userId\":" + bob + "}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.author.handle").value("alice"));
  }

  // ---- F07 タイムライン ----

  @Test
  void すべてタブは全員の投稿が新しい順に並び同時刻はIDの降順() throws Exception {
    long p1 = insertPost(alice, "1", BASE);
    long p2 = insertPost(bob, "2", BASE.plusMinutes(1));
    long p3 = insertPost(carol, "3", BASE.plusMinutes(1));
    long p4 = insertPost(alice, "4", BASE.plusMinutes(2));

    timeline(alice, "all", null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[*].id").value(contains(
            (int) p4, (int) p3, (int) p2, (int) p1)))
        .andExpect(jsonPath("$.items[0].createdAt").value("2026-11-01T12:02:00Z"))
        .andExpect(jsonPath("$.items[0].viewCount").doesNotExist())
        .andExpect(jsonPath("$.nextCursor").value(nullValue()))
        .andExpect(jsonPath("$.newestCursor").value(notNullValue()));
  }

  @Test
  void tab未指定はすべてタブになる() throws Exception {
    insertPost(bob, "bob", BASE);
    mockMvc.perform(get("/api/posts").cookie(accessCookie(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(1)));
  }

  @Test
  void 投稿25件は20件と5件に分かれて重複も欠落もしない() throws Exception {
    List<Long> expected = new ArrayList<>();
    for (int i = 0; i < 25; i++) {
      // 同時刻の投稿を混ぜても境界で重複・欠落しないこと
      expected.add(0, insertPost(i % 2 == 0 ? alice : bob, "p" + i, BASE.plusMinutes(i / 3)));
    }

    String first = timeline(alice, "all", null)
        .andExpect(jsonPath("$.items", hasSize(20)))
        .andExpect(jsonPath("$.nextCursor").value(notNullValue()))
        .andReturn().getResponse().getContentAsString();
    String second = timeline(alice, "all", JsonPath.read(first, "$.nextCursor"))
        .andExpect(jsonPath("$.items", hasSize(5)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()))
        .andExpect(jsonPath("$.newestCursor").value(nullValue()))
        .andReturn().getResponse().getContentAsString();

    List<Long> actual = new ArrayList<>();
    actual.addAll(ids(first));
    actual.addAll(ids(second));
    assertThat(actual).isEqualTo(expected);
    assertThat(new HashSet<>(actual)).hasSize(25);
  }

  @Test
  void フォロー中タブは自分とフォロー先の投稿だけ() throws Exception {
    follow(alice, bob);
    long own = insertPost(alice, "alice", BASE);
    long followee = insertPost(bob, "bob", BASE.plusMinutes(1));
    insertPost(carol, "carol", BASE.plusMinutes(2));

    timeline(alice, "following", null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[*].id").value(contains((int) followee, (int) own)));
  }

  @Test
  void 投稿が0件なら空の一覧でカーソルはどちらもnull() throws Exception {
    timeline(alice, "following", null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(0)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()))
        .andExpect(jsonPath("$.newestCursor").value(nullValue()));
  }

  @Test
  void tabやcursorが不正なら400() throws Exception {
    timeline(alice, "popular", null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
    timeline(alice, "ALL", null).andExpect(status().isBadRequest());
    timeline(alice, "all", "not-a-cursor!").andExpect(status().isBadRequest());
    timeline(alice, "all", "Zm9vYmFy").andExpect(status().isBadRequest());
  }

  @Test
  void 未ログインのタイムラインは401() throws Exception {
    mockMvc.perform(get("/api/posts")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/posts/new-count")).andExpect(status().isUnauthorized());
  }

  // ---- F07 新着件数 ----

  @Test
  void 新着件数は先頭より新しい自分以外の投稿だけを数える() throws Exception {
    insertPost(bob, "old", BASE);
    String since = newestCursor(alice, "all");

    insertPost(bob, "new1", BASE.plusMinutes(1));
    insertPost(carol, "new2", BASE.plusMinutes(2));
    insertPost(alice, "own", BASE.plusMinutes(3));

    newCount(alice, "all", since)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.count").value(2));
  }

  @Test
  void 新着件数のフォロー中はフォロー先だけを数える() throws Exception {
    follow(alice, bob);
    insertPost(alice, "own", BASE);
    String since = newestCursor(alice, "following");

    insertPost(bob, "followee", BASE.plusMinutes(1));
    insertPost(carol, "stranger", BASE.plusMinutes(2));

    newCount(alice, "following", since).andExpect(jsonPath("$.count").value(1));
    newCount(alice, "all", since).andExpect(jsonPath("$.count").value(2));
  }

  @Test
  void sinceを省略すると自分以外の全投稿を数え上限は100() throws Exception {
    for (int i = 0; i < 101; i++) {
      insertPost(bob, "p" + i, BASE.plusSeconds(i));
    }
    insertPost(alice, "own", BASE);

    newCount(alice, "all", null).andExpect(jsonPath("$.count").value(100));
  }

  @Test
  void 新着件数のtabやsinceが不正なら400() throws Exception {
    newCount(alice, "popular", null).andExpect(status().isBadRequest());
    newCount(alice, "all", "%%%").andExpect(status().isBadRequest());
  }

  // ---- F08 投稿詳細 ----

  @Test
  void 投稿詳細は全員分のいいね数とコメント数と自分がいいね済みかを返す() throws Exception {
    long postId = insertPost(alice, "詳細", BASE);
    jdbcTemplate.update("INSERT INTO likes (user_id, post_id) VALUES (?, ?)", bob, postId);
    jdbcTemplate.update("INSERT INTO comments (post_id, user_id, body) VALUES (?, ?, 'b')",
        postId, bob);
    jdbcTemplate.update("INSERT INTO comments (post_id, user_id, body) VALUES (?, ?, 'c')",
        postId, carol);

    mockMvc.perform(get("/api/posts/" + postId).cookie(accessCookie(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(postId))
        .andExpect(jsonPath("$.body").value("詳細"))
        .andExpect(jsonPath("$.author.handle").value("alice"))
        .andExpect(jsonPath("$.likeCount").value(1))
        .andExpect(jsonPath("$.commentCount").value(2))
        .andExpect(jsonPath("$.likedByMe").value(false))
        .andExpect(jsonPath("$.viewCount").doesNotExist());

    mockMvc.perform(get("/api/posts/" + postId).cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.likedByMe").value(true));
  }

  @Test
  void 存在しない投稿やIDが数値でない投稿詳細は404() throws Exception {
    mockMvc.perform(get("/api/posts/99999").cookie(accessCookie(alice)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    mockMvc.perform(get("/api/posts/abc").cookie(accessCookie(alice)))
        .andExpect(status().isNotFound());
  }

  @Test
  void 未ログインの投稿詳細は401() throws Exception {
    long postId = insertPost(alice, "詳細", BASE);
    mockMvc.perform(get("/api/posts/" + postId)).andExpect(status().isUnauthorized());
  }

  // ---- F06 投稿編集・削除 ----

  @Test
  void 自分の投稿を編集すると編集済みになりコメントといいねは維持される() throws Exception {
    long postId = insertPost(alice, "前", BASE);
    jdbcTemplate.update("INSERT INTO likes (user_id, post_id) VALUES (?, ?)", bob, postId);
    jdbcTemplate.update("INSERT INTO comments (post_id, user_id, body) VALUES (?, ?, 'b')",
        postId, bob);

    updatePost(alice, postId, "{\"body\":\"  後\\r\\nの本文  \"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(postId))
        .andExpect(jsonPath("$.body").value("後\nの本文"))
        .andExpect(jsonPath("$.author.handle").value("alice"))
        .andExpect(jsonPath("$.edited").value(true))
        .andExpect(jsonPath("$.likeCount").value(1))
        .andExpect(jsonPath("$.commentCount").value(1));

    // 他のユーザーから見ても編集済み
    mockMvc.perform(get("/api/posts/" + postId).cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.body").value("後\nの本文"))
        .andExpect(jsonPath("$.edited").value(true))
        .andExpect(jsonPath("$.likedByMe").value(true));
  }

  @Test
  void 本文が変わらない編集では編集済みにならない() throws Exception {
    long postId = insertPost(alice, "同じ", BASE);
    updatePost(alice, postId, "{\"body\":\" 同じ \"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.edited").value(false));
  }

  @Test
  void 編集で本文が空や281文字なら400で変わらない() throws Exception {
    long postId = insertPost(alice, "元", BASE);
    updatePost(alice, postId, "{\"body\":\"   \"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("body"));
    updatePost(alice, postId, "{}").andExpect(status().isBadRequest());
    updatePost(alice, postId, "{\"body\":\"" + "あ".repeat(281) + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].message").value("280文字以内で入力してください"));
    updatePost(alice, postId, "{\"body\":\"" + "😀".repeat(280) + "\"}")
        .andExpect(status().isOk());
  }

  @Test
  void 画像付きの投稿は本文を空に編集できる() throws Exception {
    String key = uploadImage(alice, "post");
    long postId = JsonPath.parse(createPost(alice,
            "{\"body\":\"元\",\"imageKeys\":" + jsonArray(List.of(key)) + "}")
        .andReturn().getResponse().getContentAsString()).read("$.id", Long.class);

    updatePost(alice, postId, "{\"body\":\"\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.body").value(""))
        .andExpect(jsonPath("$.edited").value(true))
        .andExpect(jsonPath("$.images", hasSize(1)));
  }

  @Test
  void 他人の投稿はAPIで直接編集削除しても403で変わらない() throws Exception {
    long postId = insertPost(alice, "アリスの投稿", BASE);

    updatePost(bob, postId, "{\"body\":\"書き換え\"}")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"))
        .andExpect(jsonPath("$.message").value("この操作は許可されていません"));
    deletePost(bob, postId).andExpect(status().isForbidden());

    assertThat(jdbcTemplate.queryForObject("SELECT body FROM posts", String.class))
        .isEqualTo("アリスの投稿");
    assertThat(countPosts()).isEqualTo(1);
  }

  @Test
  void 投稿者はリクエストの内容で変えられない() throws Exception {
    long postId = insertPost(alice, "前", BASE);
    updatePost(alice, postId, "{\"body\":\"後\",\"userId\":" + bob + "}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.author.handle").value("alice"));
    assertThat(jdbcTemplate.queryForObject("SELECT user_id FROM posts", Long.class))
        .isEqualTo(alice);
  }

  @Test
  void 自分の投稿を削除するとコメントといいねも消え他のユーザーからも見えなくなる() throws Exception {
    long postId = insertPost(alice, "消す", BASE);
    long other = insertPost(alice, "残す", BASE.plusMinutes(1));
    for (long user : List.of(alice, bob, carol)) {
      jdbcTemplate.update("INSERT INTO likes (user_id, post_id) VALUES (?, ?)", user, postId);
      jdbcTemplate.update("INSERT INTO comments (post_id, user_id, body) VALUES (?, ?, 'c')",
          postId, user);
    }
    jdbcTemplate.update("INSERT INTO likes (user_id, post_id) VALUES (?, ?)", bob, other);

    deletePost(alice, postId).andExpect(status().isNoContent());

    assertThat(countPosts()).isEqualTo(1);
    assertThat(jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM comments", Integer.class)).isZero();
    assertThat(jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM likes", Integer.class)).isEqualTo(1);

    timeline(bob, "all", null)
        .andExpect(jsonPath("$.items[*].id", contains((int) other)));
    mockMvc.perform(get("/api/posts/" + postId).cookie(accessCookie(bob)))
        .andExpect(status().isNotFound());
  }

  @Test
  void 画像付きの投稿を削除するとS3とアップロードの記録からも画像が消える() throws Exception {
    List<String> keys = List.of(uploadImage(alice, "post"), uploadImage(alice, "post"));
    long postId = JsonPath.parse(createPost(alice, "{\"imageKeys\":" + jsonArray(keys) + "}")
        .andReturn().getResponse().getContentAsString()).read("$.id", Long.class);
    String otherKey = uploadImage(alice, "post");
    createPost(alice, "{\"imageKeys\":" + jsonArray(List.of(otherKey)) + "}");
    assertThat(keys).allMatch(this::existsInS3);

    deletePost(alice, postId).andExpect(status().isNoContent());

    assertThat(keys).noneMatch(this::existsInS3);
    assertThat(jdbcTemplate.queryForList("SELECT image_key FROM uploads", String.class))
        .containsExactly(otherKey);
    assertThat(jdbcTemplate.queryForList("SELECT image_key FROM post_images", String.class))
        .containsExactly(otherKey);
    assertThat(existsInS3(otherKey)).isTrue();
  }

  @Test
  void タイムラインは投稿ごとの画像と投稿者のアイコンを返す() throws Exception {
    String avatar = uploadImage(bob, "avatar");
    jdbcTemplate.update("UPDATE users SET avatar_key = ? WHERE id = ?", avatar, bob);
    String key = uploadImage(bob, "post");
    createPost(bob, "{\"imageKeys\":" + jsonArray(List.of(key)) + "}");
    insertPost(alice, "画像なし", LocalDateTime.of(2000, 1, 1, 0, 0));

    timeline(alice, "all", null)
        .andExpect(jsonPath("$.items", hasSize(2)))
        .andExpect(jsonPath("$.items[0].images", hasSize(1)))
        .andExpect(jsonPath("$.items[0].images[0].url", containsString(key)))
        .andExpect(jsonPath("$.items[0].author.avatarUrl", containsString(avatar)))
        .andExpect(jsonPath("$.items[1].images", hasSize(0)))
        .andExpect(jsonPath("$.items[1].author.avatarUrl").value(nullValue()));
  }

  @Test
  void 存在しないか削除済みの投稿の編集削除は404() throws Exception {
    long postId = insertPost(alice, "本文", BASE);
    deletePost(alice, postId).andExpect(status().isNoContent());

    updatePost(alice, postId, "{\"body\":\"編集\"}")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("投稿が見つかりません"));
    deletePost(alice, postId).andExpect(status().isNotFound());
    deletePost(alice, 99999).andExpect(status().isNotFound());
  }

  @Test
  void 未ログインの編集削除は401でJSON以外の編集は415() throws Exception {
    long postId = insertPost(alice, "本文", BASE);
    mockMvc.perform(put("/api/posts/" + postId)
            .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"編集\"}"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(delete("/api/posts/" + postId)).andExpect(status().isUnauthorized());
    mockMvc.perform(put("/api/posts/" + postId)
            .cookie(accessCookie(alice))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED).content("body=x"))
        .andExpect(status().isUnsupportedMediaType());
    assertThat(jdbcTemplate.queryForObject("SELECT body FROM posts", String.class))
        .isEqualTo("本文");
  }

  // ---- ヘルパー ----

  private ResultActions updatePost(long userId, long id, String json) throws Exception {
    return mockMvc.perform(put("/api/posts/" + id)
        .cookie(accessCookie(userId))
        .contentType(MediaType.APPLICATION_JSON)
        .content(json));
  }

  private ResultActions deletePost(long userId, long id) throws Exception {
    return mockMvc.perform(delete("/api/posts/" + id).cookie(accessCookie(userId)));
  }

  private void follow(long follower, long followee) {
    jdbcTemplate.update(
        "INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", follower, followee);
  }

  private static String jsonArray(List<String> values) {
    return values.stream().map(v -> "\"" + v + "\"").toList().toString().replace(" ", "");
  }

  private int countPosts() {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM posts", Integer.class);
  }

  private ResultActions createPost(long userId, String json) throws Exception {
    return mockMvc.perform(post("/api/posts")
        .cookie(accessCookie(userId))
        .contentType(MediaType.APPLICATION_JSON)
        .content(json));
  }

  private ResultActions timeline(long userId, String tab, String cursor) throws Exception {
    var request = get("/api/posts").cookie(accessCookie(userId)).param("tab", tab);
    if (cursor != null) {
      request.param("cursor", cursor);
    }
    return mockMvc.perform(request);
  }

  private ResultActions newCount(long userId, String tab, String since) throws Exception {
    var request = get("/api/posts/new-count").cookie(accessCookie(userId)).param("tab", tab);
    if (since != null) {
      request.param("since", since);
    }
    return mockMvc.perform(request);
  }

  private String newestCursor(long userId, String tab) throws Exception {
    String json = timeline(userId, tab, null).andReturn().getResponse().getContentAsString();
    return JsonPath.read(json, "$.newestCursor");
  }

  private static List<Long> ids(String json) {
    List<Number> ids = JsonPath.read(json, "$.items[*].id");
    return ids.stream().map(Number::longValue).toList();
  }
}
