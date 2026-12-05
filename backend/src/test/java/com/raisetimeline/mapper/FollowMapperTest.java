package com.raisetimeline.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.raisetimeline.MapperTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * FollowMapper の SQL を PostgreSQL で確かめる（F13）.
 *
 * <p>観点（状態遷移）: 未フォロー → フォロー → フォロー（二重） → 解除 → 解除（二重）で件数が二重に変わらない.
 * 自分自身のフォローは DB の CHECK 制約でも防ぐ（R06）. 一覧（F14）は UserMapperTest で確かめる.
 */
class FollowMapperTest extends MapperTestBase {

  @Autowired
  private FollowMapper followMapper;

  private long alice;
  private long bob;
  private long carol;

  @BeforeEach
  void createUsers() {
    alice = data.insertUser("alice", "アリス");
    bob = data.insertUser("bob", "ボブ");
    carol = data.insertUser("carol", "キャロル");
  }

  @Test
  void フォローと解除を二重に実行しても件数は二重に変わらない() {
    assertThat(followMapper.insert(alice, bob)).isEqualTo(1);
    assertThat(followMapper.countFollowers(bob)).isEqualTo(1);

    assertThat(followMapper.insert(alice, bob)).as("フォロー済みなら何もしない").isZero();
    assertThat(followMapper.countFollowers(bob)).isEqualTo(1);

    assertThat(followMapper.delete(alice, bob)).isEqualTo(1);
    assertThat(followMapper.countFollowers(bob)).isZero();

    assertThat(followMapper.delete(alice, bob)).as("未フォローの解除も何もしない").isZero();
    assertThat(followMapper.countFollowers(bob)).isZero();
  }

  @Test
  void フォロワー数はフォローされている側で数え_向きを区別する() {
    followMapper.insert(alice, bob);
    followMapper.insert(carol, bob);
    followMapper.insert(bob, alice);

    assertThat(followMapper.countFollowers(bob)).isEqualTo(2);
    assertThat(followMapper.countFollowers(alice)).isEqualTo(1);
    assertThat(followMapper.countFollowers(carol)).isZero();
  }

  @Test
  void 解除は指定した向きのフォローだけを消す() {
    followMapper.insert(alice, bob);
    followMapper.insert(bob, alice);

    followMapper.delete(alice, bob);

    assertThat(followMapper.countFollowers(bob)).isZero();
    assertThat(followMapper.countFollowers(alice)).isEqualTo(1);
  }

  @Test
  void 自分自身のフォローはDBのCHECK制約で拒否される() {
    assertThatThrownBy(() -> followMapper.insert(alice, alice))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("ck_follows_not_self");
  }

  @Test
  void 存在しないユーザーのフォローは外部キー制約で拒否される() {
    assertThatThrownBy(() -> followMapper.insert(alice, 999))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
