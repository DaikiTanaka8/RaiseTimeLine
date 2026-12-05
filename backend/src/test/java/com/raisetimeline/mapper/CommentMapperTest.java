package com.raisetimeline.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.raisetimeline.MapperTestBase;
import com.raisetimeline.entity.Comment;
import com.raisetimeline.entity.CommentWithAuthor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * CommentMapper の SQL を PostgreSQL で確かめる（F08〜F10）.
 *
 * <p>観点: 古い順の並びとカーソル境界（R14）・本文の CHECK 制約 1〜140 文字（R03）・更新日時（R08）.
 */
class CommentMapperTest extends MapperTestBase {

  @Autowired
  private CommentMapper commentMapper;

  private long alice;
  private long bob;
  private long postId;

  @BeforeEach
  void createPost() {
    alice = data.insertUser("alice", "アリス");
    bob = data.insertUser("bob", "ボブ");
    postId = data.insertPost(alice, "投稿", BASE);
  }

  @Test
  void 登録すると採番されたIDが設定され_コメントした人の情報と一緒に取得できる() {
    Comment comment = newComment(bob, "いいですね");
    commentMapper.insert(comment);

    assertThat(comment.getId()).isNotNull();
    Comment found = commentMapper.findById(comment.getId()).orElseThrow();
    assertThat(found.getPostId()).isEqualTo(postId);
    assertThat(found.getUserId()).isEqualTo(bob);
    CommentWithAuthor withAuthor = commentMapper.findByIdWithAuthor(comment.getId()).orElseThrow();
    assertThat(withAuthor.getBody()).isEqualTo("いいですね");
    assertThat(withAuthor.getAuthorHandle()).isEqualTo("bob");
    assertThat(withAuthor.getAuthorDisplayName()).isEqualTo("ボブ");
    assertThat(withAuthor.getCreatedAt()).isEqualTo(withAuthor.getUpdatedAt());
  }

  @Test
  void 存在しないIDは空() {
    assertThat(commentMapper.findById(999)).isEmpty();
    assertThat(commentMapper.findByIdWithAuthor(999)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 140})
  void 本文は1文字から140文字まで保存できる(int length) {
    Comment comment = newComment(bob, "あ".repeat(length));
    commentMapper.insert(comment);

    assertThat(commentMapper.findById(comment.getId()).orElseThrow().getBody()).hasSize(length);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 141})
  void 本文が空や141文字だとDBの制約で拒否される(int length) {
    Comment comment = newComment(bob, "あ".repeat(length));

    assertThatThrownBy(() -> commentMapper.insert(comment))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 存在しない投稿へのコメントは外部キー制約で拒否される() {
    Comment comment = newComment(bob, "本文");
    comment.setPostId(999L);

    assertThatThrownBy(() -> commentMapper.insert(comment))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 投稿のコメントだけを古い順_同時刻はIDの小さい順に返す() {
    long otherPost = data.insertPost(bob, "別の投稿", BASE);
    long c3 = data.insertComment(postId, bob, "3", BASE.plusMinutes(2));
    long c1 = data.insertComment(postId, alice, "1", BASE);
    long c2a = data.insertComment(postId, bob, "2a", BASE.plusMinutes(1));
    long c2b = data.insertComment(postId, bob, "2b", BASE.plusMinutes(1));
    data.insertComment(otherPost, alice, "別の投稿のコメント", BASE);

    assertThat(commentMapper.findByPostId(postId, null, null, 20))
        .extracting(CommentWithAuthor::getId).containsExactly(c1, c2a, c2b, c3);
  }

  @Test
  void カーソルより新しいコメントだけを返し_同時刻ならIDの大きいものが続きになる() {
    long c1 = data.insertComment(postId, alice, "1", BASE);
    long c2a = data.insertComment(postId, bob, "2a", BASE.plusMinutes(1));
    long c2b = data.insertComment(postId, bob, "2b", BASE.plusMinutes(1));
    long c3 = data.insertComment(postId, bob, "3", BASE.plusMinutes(2));

    assertThat(c1).isPositive();
    assertThat(commentMapper.findByPostId(postId, BASE.plusMinutes(1), c2a, 20))
        .extracting(CommentWithAuthor::getId).containsExactly(c2b, c3);
    assertThat(commentMapper.findByPostId(postId, BASE.plusMinutes(2), c3, 20)).isEmpty();
  }

  @Test
  void 指定件数までしか返さない() {
    for (int i = 0; i < 5; i++) {
      data.insertComment(postId, bob, "c" + i, BASE.plusMinutes(i));
    }

    assertThat(commentMapper.findByPostId(postId, null, null, 3)).hasSize(3);
  }

  @Test
  void 本文を更新すると更新日時が新しくなる_存在しないIDは0件() {
    long commentId = data.insertComment(postId, bob, "前", BASE);

    assertThat(commentMapper.updateBody(commentId, "後")).isEqualTo(1);
    assertThat(commentMapper.updateBody(999, "後")).isZero();

    CommentWithAuthor found = commentMapper.findByIdWithAuthor(commentId).orElseThrow();
    assertThat(found.getBody()).isEqualTo("後");
    assertThat(found.getUpdatedAt()).isAfter(found.getCreatedAt());
  }

  @Test
  void 削除すると1件_2回目は0件() {
    long commentId = data.insertComment(postId, bob, "消す", BASE);

    assertThat(commentMapper.delete(commentId)).isEqualTo(1);
    assertThat(commentMapper.delete(commentId)).isZero();
    assertThat(commentMapper.findById(commentId)).isEmpty();
  }

  private Comment newComment(long userId, String body) {
    Comment comment = new Comment();
    comment.setPostId(postId);
    comment.setUserId(userId);
    comment.setBody(body);
    return comment;
  }
}
