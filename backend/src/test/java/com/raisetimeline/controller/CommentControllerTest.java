package com.raisetimeline.controller;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** F09 コメント投稿・F10 コメント編集削除・F08 コメント一覧の受け入れ条件. */
class CommentControllerTest extends IntegrationTestBase {

  private static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 12, 0);

  @Autowired
  private MockMvc mockMvc;

  private long alice;
  private long bob;
  private long carol;
  private long postId;

  @BeforeEach
  void setUp() {
    alice = insertUser("alice", "アリス");
    bob = insertUser("bob", "ボブ");
    carol = insertUser("carol", "キャロル");
    postId = insertPost(alice, "アリスの投稿", BASE);
  }

  // ---- F09 コメント投稿 ----

  @Test
  void 第三者がコメントすると201で投稿者から見てコメント数が増える() throws Exception {
    createComment(bob, postId, "{\"body\":\"  いいですね\\r\\n！  \"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(notNullValue()))
        .andExpect(jsonPath("$.body").value("いいですね\n！"))
        .andExpect(jsonPath("$.author.handle").value("bob"))
        .andExpect(jsonPath("$.author.displayName").value("ボブ"))
        .andExpect(jsonPath("$.author.avatarUrl").value(nullValue()))
        .andExpect(jsonPath("$.author.email").doesNotExist())
        .andExpect(jsonPath("$.createdAt").value(notNullValue()))
        .andExpect(jsonPath("$.edited").value(false));

    mockMvc.perform(get("/api/posts/" + postId).cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.commentCount").value(1));
    mockMvc.perform(get("/api/posts").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.items[0].commentCount").value(1));
  }

  @Test
  void コメントした人はリクエストの内容ではなくログイン中のユーザーになる() throws Exception {
    createComment(bob, postId, "{\"body\":\"本文\",\"userId\":" + carol + "}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.author.handle").value("bob"));
    assertThat(jdbcTemplate.queryForObject("SELECT user_id FROM comments", Long.class))
        .isEqualTo(bob);
  }

  @Test
  void 自分の投稿にもコメントでき複数人のコメントはすべて数える() throws Exception {
    createComment(alice, postId, "{\"body\":\"自分で\"}").andExpect(status().isCreated());
    createComment(bob, postId, "{\"body\":\"ボブ\"}").andExpect(status().isCreated());
    createComment(carol, postId, "{\"body\":\"キャロル\"}").andExpect(status().isCreated());

    mockMvc.perform(get("/api/posts/" + postId).cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.commentCount").value(3));
  }

  @Test
  void 空や空白だけや141文字のコメントは400() throws Exception {
    createComment(bob, postId, "{\"body\":\"   \"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("body"))
        .andExpect(jsonPath("$.fieldErrors[0].message").value("コメントを入力してください"));
    createComment(bob, postId, "{}")
        .andExpect(status().isBadRequest());
    createComment(bob, postId, "{\"body\":\"" + "あ".repeat(141) + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors[0].message").value("140文字以内で入力してください"));
    assertThat(countComments()).isZero();
  }

  @Test
  void 絵文字140文字は1文字ずつ数えて投稿できる() throws Exception {
    createComment(bob, postId, "{\"body\":\"" + "😀".repeat(140) + "\"}")
        .andExpect(status().isCreated());
  }

  @Test
  void 存在しない投稿へのコメントと一覧は404() throws Exception {
    createComment(bob, 99999, "{\"body\":\"本文\"}")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("投稿が見つかりません"));
    mockMvc.perform(get("/api/posts/99999/comments").cookie(accessCookie(bob)))
        .andExpect(status().isNotFound());
  }

  @Test
  void 未ログインは401でJSON以外は415() throws Exception {
    mockMvc.perform(post("/api/posts/" + postId + "/comments")
            .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"本文\"}"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(post("/api/posts/" + postId + "/comments")
            .cookie(accessCookie(bob))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED).content("body=x"))
        .andExpect(status().isUnsupportedMediaType());
    mockMvc.perform(get("/api/posts/" + postId + "/comments"))
        .andExpect(status().isUnauthorized());
  }

  // ---- コメント一覧（F08） ----

  @Test
  void コメント一覧は古い順で同時刻はIDの昇順() throws Exception {
    long c1 = insertComment(postId, bob, "1", BASE.plusMinutes(1));
    long c3 = insertComment(postId, carol, "3", BASE.plusMinutes(2));
    long c2 = insertComment(postId, alice, "2", BASE.plusMinutes(1));
    insertComment(insertPost(bob, "別の投稿", BASE), bob, "別", BASE);

    String json = comments(alice, postId, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(3)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()))
        .andReturn().getResponse().getContentAsString();
    assertThat(ids(json)).containsExactly(c1, c2, c3);
  }

  @Test
  void コメント25件は20件と5件に分かれて重複も欠落もしない() throws Exception {
    List<Long> expected = new ArrayList<>();
    for (int i = 0; i < 25; i++) {
      // 同時刻のコメントを混ぜる
      expected.add(insertComment(postId, bob, "c" + i, BASE.plusMinutes(i / 2)));
    }

    String first = comments(alice, postId, null)
        .andExpect(jsonPath("$.items", hasSize(20)))
        .andExpect(jsonPath("$.nextCursor").value(notNullValue()))
        .andReturn().getResponse().getContentAsString();
    String cursor = JsonPath.read(first, "$.nextCursor");
    String second = comments(alice, postId, cursor)
        .andExpect(jsonPath("$.items", hasSize(5)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()))
        .andReturn().getResponse().getContentAsString();

    List<Long> all = new ArrayList<>(ids(first));
    all.addAll(ids(second));
    assertThat(all).containsExactlyElementsOf(expected);

    mockMvc.perform(get("/api/posts/" + postId).cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.commentCount").value(25));
  }

  @Test
  void コメント一覧のcursorが不正なら400() throws Exception {
    comments(alice, postId, "%%%").andExpect(status().isBadRequest());
  }

  // ---- F10 コメント編集・削除 ----

  @Test
  void 自分のコメントを編集すると編集済みになる() throws Exception {
    long id = insertComment(postId, bob, "前", BASE);
    updateComment(bob, id, "{\"body\":\" 後 \"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.body").value("後"))
        .andExpect(jsonPath("$.author.handle").value("bob"))
        .andExpect(jsonPath("$.edited").value(true));
  }

  @Test
  void 本文が変わらない編集では編集済みにならない() throws Exception {
    long id = insertComment(postId, bob, "同じ", BASE);
    updateComment(bob, id, "{\"body\":\"同じ\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.edited").value(false));
  }

  @Test
  void 編集で本文が空や141文字なら400で変わらない() throws Exception {
    long id = insertComment(postId, bob, "元", BASE);
    updateComment(bob, id, "{\"body\":\"\"}").andExpect(status().isBadRequest());
    updateComment(bob, id, "{\"body\":\"" + "あ".repeat(141) + "\"}")
        .andExpect(status().isBadRequest());
    assertThat(jdbcTemplate.queryForObject("SELECT body FROM comments", String.class))
        .isEqualTo("元");
  }

  @Test
  void 他人のコメントは投稿者でも編集削除できず403() throws Exception {
    long id = insertComment(postId, bob, "ボブのコメント", BASE);

    updateComment(alice, id, "{\"body\":\"書き換え\"}")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"))
        .andExpect(jsonPath("$.message").value("この操作は許可されていません"));
    deleteComment(alice, id).andExpect(status().isForbidden());
    deleteComment(carol, id).andExpect(status().isForbidden());

    assertThat(jdbcTemplate.queryForObject("SELECT body FROM comments", String.class))
        .isEqualTo("ボブのコメント");
  }

  @Test
  void 自分のコメントを削除すると204でコメント数が減る() throws Exception {
    long id = insertComment(postId, bob, "消す", BASE);
    insertComment(postId, carol, "残る", BASE);

    deleteComment(bob, id).andExpect(status().isNoContent());

    assertThat(countComments()).isEqualTo(1);
    mockMvc.perform(get("/api/posts/" + postId).cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.commentCount").value(1));
  }

  @Test
  void 存在しないコメントの編集削除は404() throws Exception {
    updateComment(bob, 99999, "{\"body\":\"本文\"}")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("コメントは削除されています"));
    deleteComment(bob, 99999).andExpect(status().isNotFound());
  }

  @Test
  void 投稿が削除されたコメントの編集は404() throws Exception {
    long id = insertComment(postId, bob, "本文", BASE);
    jdbcTemplate.update("DELETE FROM posts WHERE id = ?", postId);

    updateComment(bob, id, "{\"body\":\"編集\"}").andExpect(status().isNotFound());
  }

  // ---- ヘルパー ----

  private long insertComment(long post, long userId, String body, LocalDateTime createdAt) {
    Timestamp at = Timestamp.valueOf(createdAt);
    return jdbcTemplate.queryForObject("""
        INSERT INTO comments (post_id, user_id, body, created_at, updated_at)
        VALUES (?, ?, ?, ?, ?) RETURNING id
        """, Long.class, post, userId, body, at, at);
  }

  private int countComments() {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM comments", Integer.class);
  }

  private ResultActions createComment(long userId, long post, String json) throws Exception {
    return mockMvc.perform(post("/api/posts/" + post + "/comments")
        .cookie(accessCookie(userId))
        .contentType(MediaType.APPLICATION_JSON)
        .content(json));
  }

  private ResultActions comments(long userId, long post, String cursor) throws Exception {
    var request = get("/api/posts/" + post + "/comments").cookie(accessCookie(userId));
    if (cursor != null) {
      request.param("cursor", cursor);
    }
    return mockMvc.perform(request);
  }

  private ResultActions updateComment(long userId, long id, String json) throws Exception {
    return mockMvc.perform(put("/api/comments/" + id)
        .cookie(accessCookie(userId))
        .contentType(MediaType.APPLICATION_JSON)
        .content(json));
  }

  private ResultActions deleteComment(long userId, long id) throws Exception {
    return mockMvc.perform(delete("/api/comments/" + id).cookie(accessCookie(userId)));
  }

  private static List<Long> ids(String json) {
    List<Number> ids = JsonPath.read(json, "$.items[*].id");
    return ids.stream().map(Number::longValue).toList();
  }
}
