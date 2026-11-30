package com.raisetimeline.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** F13 フォロー／フォロー解除・F14 フォロー・フォロワー一覧の受け入れ条件. */
class FollowControllerTest extends IntegrationTestBase {

  private static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 12, 0);

  @Autowired
  private MockMvc mockMvc;

  private long alice;
  private long bob;
  private long carol;

  @BeforeEach
  void setUp() {
    alice = insertUser("alice", "アリス");
    bob = insertUser("bob", "ボブ");
    carol = insertUser("carol", "キャロル");
  }

  @Test
  void フォローすると相手のフォロワー数と自分のフォロー数が1増える() throws Exception {
    follow(alice, "bob")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.followedByMe").value(true))
        .andExpect(jsonPath("$.followerCount").value(1));

    mockMvc.perform(get("/api/users/bob").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.followerCount").value(1))
        .andExpect(jsonPath("$.followedByMe").value(true));
    mockMvc.perform(get("/api/users/alice").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.followingCount").value(1));
  }

  @Test
  void 二重にフォローしても1件のまま() throws Exception {
    follow(alice, "bob");
    follow(alice, "BOB")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.followedByMe").value(true))
        .andExpect(jsonPath("$.followerCount").value(1));
    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM follows", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void 解除するとフォロワー数が減り未フォローの解除も200() throws Exception {
    follow(alice, "bob");
    follow(carol, "bob");

    unfollow(alice, "bob")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.followedByMe").value(false))
        .andExpect(jsonPath("$.followerCount").value(1));
    unfollow(alice, "bob")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.followedByMe").value(false))
        .andExpect(jsonPath("$.followerCount").value(1));
  }

  @Test
  void 自分自身はフォローも解除もできない() throws Exception {
    follow(alice, "alice")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("SELF_FOLLOW"))
        .andExpect(jsonPath("$.message").value("自分自身はフォローできません"));
    unfollow(alice, "ALICE").andExpect(status().isBadRequest());
    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM follows", Integer.class))
        .isZero();
  }

  @Test
  void 存在しないユーザーは404() throws Exception {
    follow(alice, "nobody")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("ユーザーが見つかりません"));
    unfollow(alice, "nobody").andExpect(status().isNotFound());
    mockMvc.perform(get("/api/users/nobody/following").cookie(accessCookie(alice)))
        .andExpect(status().isNotFound());
    mockMvc.perform(get("/api/users/nobody/followers").cookie(accessCookie(alice)))
        .andExpect(status().isNotFound());
  }

  @Test
  void 未ログインは401でJSON以外のフォローは415() throws Exception {
    mockMvc.perform(post("/api/users/bob/follow")
            .contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(post("/api/users/bob/follow")
            .cookie(accessCookie(alice))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED))
        .andExpect(status().isUnsupportedMediaType());
    mockMvc.perform(get("/api/users/bob/followers")).andExpect(status().isUnauthorized());
    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM follows", Integer.class))
        .isZero();
  }

  @Test
  void フォローすると相手の投稿がフォロー中タイムラインに出て解除すると消える() throws Exception {
    insertPost(bob, "ボブの投稿", BASE);

    mockMvc.perform(get("/api/posts").param("tab", "following").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.items", hasSize(0)));
    follow(alice, "bob");
    mockMvc.perform(get("/api/posts").param("tab", "following").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.items[*].body", contains("ボブの投稿")));
    unfollow(alice, "bob");
    mockMvc.perform(get("/api/posts").param("tab", "following").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void フォローは片方向で相手は自動でフォローしない() throws Exception {
    follow(alice, "bob");
    mockMvc.perform(get("/api/users/alice").cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.followedByMe").value(false))
        .andExpect(jsonPath("$.followerCount").value(0));
  }

  @Test
  void フォロー中一覧はフォロー日時の新しい順() throws Exception {
    insertFollow(alice, bob, BASE);
    insertFollow(alice, carol, BASE.plusMinutes(1));

    mockMvc.perform(get("/api/users/alice/following").cookie(accessCookie(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[*].handle", contains("carol", "bob")))
        .andExpect(jsonPath("$.items[0].followedByMe").value(true))
        .andExpect(jsonPath("$.items[0].email").doesNotExist())
        .andExpect(jsonPath("$.nextCursor").isEmpty());
  }

  @Test
  void フォロワー一覧の件数とフォロワー数が一致する() throws Exception {
    insertFollow(bob, alice, BASE);
    insertFollow(carol, alice, BASE.plusMinutes(1));

    mockMvc.perform(get("/api/users/alice/followers").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.items[*].handle", contains("carol", "bob")));
    mockMvc.perform(get("/api/users/alice").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.followerCount").value(2));
  }

  @Test
  void 一覧のフォロー済みは閲覧者から見た状態() throws Exception {
    // アリスはボブとキャロルをフォロー. ボブはキャロルを未フォロー
    insertFollow(alice, bob, BASE);
    insertFollow(alice, carol, BASE.plusMinutes(1));

    mockMvc.perform(get("/api/users/alice/following").cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.items[*].handle", contains("carol", "bob")))
        .andExpect(jsonPath("$.items[0].followedByMe").value(false))
        .andExpect(jsonPath("$.items[1].followedByMe").value(false));

    // ボブが一覧からキャロルをフォローしても、アリスのフォローには影響しない
    follow(bob, "carol");
    mockMvc.perform(get("/api/users/alice/following").cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.items[0].followedByMe").value(true));
    mockMvc.perform(get("/api/users/alice").cookie(accessCookie(alice)))
        .andExpect(jsonPath("$.followingCount").value(2));
  }

  @Test
  void フォロワー25人は20人と5人に重複なく分かれる() throws Exception {
    // 同時刻のフォローを含めて、ユーザー id で順序が決まることも確認する
    for (int i = 0; i < 25; i++) {
      long u = insertUser("user" + i, "ユーザー" + i);
      insertFollow(u, alice, BASE.plusMinutes(i / 2));
    }

    String first = mockMvc.perform(get("/api/users/alice/followers").cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.items", hasSize(20)))
        .andReturn().getResponse().getContentAsString();
    String cursor = JsonPath.read(first, "$.nextCursor");
    assertThat(cursor).isNotNull();

    String second = mockMvc.perform(get("/api/users/alice/followers")
            .param("cursor", cursor).cookie(accessCookie(bob)))
        .andExpect(jsonPath("$.items", hasSize(5)))
        .andExpect(jsonPath("$.nextCursor").isEmpty())
        .andReturn().getResponse().getContentAsString();

    List<String> handles = new ArrayList<>(JsonPath.read(first, "$.items[*].handle"));
    handles.addAll(JsonPath.read(second, "$.items[*].handle"));
    assertThat(new HashSet<>(handles)).hasSize(25);
    assertThat(handles.getFirst()).isEqualTo("user24");
    assertThat(handles.getLast()).isEqualTo("user0");
  }

  @Test
  void 不正なカーソルは400() throws Exception {
    mockMvc.perform(get("/api/users/alice/followers").param("cursor", "!!!")
            .cookie(accessCookie(alice)))
        .andExpect(status().isBadRequest());
  }

  private ResultActions follow(long userId, String handle) throws Exception {
    return mockMvc.perform(post("/api/users/" + handle + "/follow")
        .cookie(accessCookie(userId))
        .contentType(MediaType.APPLICATION_JSON)
        .content("{}"));
  }

  private ResultActions unfollow(long userId, String handle) throws Exception {
    return mockMvc.perform(delete("/api/users/" + handle + "/follow").cookie(accessCookie(userId)));
  }
}
