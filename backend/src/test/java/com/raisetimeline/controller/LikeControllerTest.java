package com.raisetimeline.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.raisetimeline.IntegrationTestBase;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** F11 いいね／解除の受け入れ条件. */
class LikeControllerTest extends IntegrationTestBase {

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
    postId = insertPost(alice, "アリスの投稿", LocalDateTime.of(2026, 11, 1, 12, 0));
  }

  @Test
  void 第三者がいいねすると件数1でいいね済みになり投稿者が見ても件数1() throws Exception {
    like(bob, postId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likeCount").value(1))
        .andExpect(jsonPath("$.likedByMe").value(true));

    mockMvc.perform(get("/api/posts/" + postId).cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.likeCount").value(1))
        .andExpect(jsonPath("$.likedByMe").value(false));
  }

  @Test
  void 複数人のいいねは合算されいいね済みかは閲覧者ごとに違う() throws Exception {
    like(bob, postId);
    like(carol, postId).andExpect(jsonPath("$.likeCount").value(2));

    // タイムラインでも同じ値になる
    mockMvc.perform(get("/api/posts").cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.items[0].likeCount").value(2))
        .andExpect(jsonPath("$.items[0].likedByMe").value(true));
    mockMvc.perform(get("/api/posts").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.items[0].likeCount").value(2))
        .andExpect(jsonPath("$.items[0].likedByMe").value(false));
  }

  @Test
  void 同じユーザーが2回いいねしても1件のまま() throws Exception {
    like(bob, postId);
    like(bob, postId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likeCount").value(1))
        .andExpect(jsonPath("$.likedByMe").value(true));

    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM likes", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void 解除すると件数が減り未いいねの解除も200() throws Exception {
    like(bob, postId);
    like(carol, postId);

    unlike(bob, postId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likeCount").value(1))
        .andExpect(jsonPath("$.likedByMe").value(false));
    // 2 回目（未いいね）もエラーにしない. キャロルのいいねは残る
    unlike(bob, postId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likeCount").value(1))
        .andExpect(jsonPath("$.likedByMe").value(false));
  }

  @Test
  void 自分の投稿にもいいねできる() throws Exception {
    like(alice, postId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likeCount").value(1))
        .andExpect(jsonPath("$.likedByMe").value(true));
  }

  @Test
  void 存在しない投稿へのいいねと解除は404() throws Exception {
    like(bob, 99999).andExpect(status().isNotFound());
    unlike(bob, 99999).andExpect(status().isNotFound());
  }

  @Test
  void 未ログインは401でJSON以外のいいねは415() throws Exception {
    mockMvc.perform(post("/api/posts/" + postId + "/like")
            .contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(post("/api/posts/" + postId + "/like")
            .cookie(accessCookie(bob))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED))
        .andExpect(status().isUnsupportedMediaType());
    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM likes", Integer.class))
        .isZero();
  }

  private ResultActions like(long userId, long id) throws Exception {
    return mockMvc.perform(post("/api/posts/" + id + "/like")
        .cookie(accessCookie(userId))
        .contentType(MediaType.APPLICATION_JSON)
        .content("{}"));
  }

  private ResultActions unlike(long userId, long id) throws Exception {
    return mockMvc.perform(delete("/api/posts/" + id + "/like").cookie(accessCookie(userId)));
  }
}
