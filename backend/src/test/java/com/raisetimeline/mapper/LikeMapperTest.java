package com.raisetimeline.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.raisetimeline.MapperTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * LikeMapper の SQL を PostgreSQL で確かめる（F11）.
 *
 * <p>観点（状態遷移）: 未いいね → いいね → いいね（二重） → 解除 → 解除（二重）で、件数が二重に変わらない（R04. ON CONFLICT DO NOTHING）.
 */
class LikeMapperTest extends MapperTestBase {

  @Autowired
  private LikeMapper likeMapper;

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
  void いいねと解除を二重に実行しても件数は二重に変わらない() {
    assertThat(likeMapper.countByPostId(postId)).isZero();

    likeMapper.insert(bob, postId);
    assertThat(likeMapper.countByPostId(postId)).isEqualTo(1);

    likeMapper.insert(bob, postId);
    assertThat(likeMapper.countByPostId(postId)).as("二重のいいねはエラーにせず何もしない").isEqualTo(1);

    likeMapper.delete(bob, postId);
    assertThat(likeMapper.countByPostId(postId)).isZero();

    likeMapper.delete(bob, postId);
    assertThat(likeMapper.countByPostId(postId)).as("未いいねの解除もエラーにしない").isZero();
  }

  @Test
  void 自分の投稿にもいいねでき_件数は全ユーザー分を数える() {
    likeMapper.insert(alice, postId);
    likeMapper.insert(bob, postId);

    assertThat(likeMapper.countByPostId(postId)).isEqualTo(2);
  }

  @Test
  void 解除は自分のいいねだけを消す() {
    likeMapper.insert(alice, postId);
    likeMapper.insert(bob, postId);

    likeMapper.delete(bob, postId);

    assertThat(likeMapper.countByPostId(postId)).isEqualTo(1);
  }

  @Test
  void 件数は投稿ごとに数える() {
    long otherPost = data.insertPost(bob, "別の投稿", BASE);
    likeMapper.insert(alice, otherPost);

    assertThat(likeMapper.countByPostId(postId)).isZero();
    assertThat(likeMapper.countByPostId(otherPost)).isEqualTo(1);
  }

  @Test
  void 存在しない投稿へのいいねは外部キー制約で拒否される() {
    assertThatThrownBy(() -> likeMapper.insert(alice, 999))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
