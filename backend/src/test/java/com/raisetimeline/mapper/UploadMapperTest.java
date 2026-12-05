package com.raisetimeline.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.raisetimeline.MapperTestBase;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * UploadMapper の SQL を PostgreSQL で確かめる（F12）.
 *
 * <p>観点（同値分割）: 投稿・アイコンに使える画像は「本人が」「その用途で」アップロードし「まだ使っていない」ものだけ.
 * 孤児画像（どこにも使われずに猶予時間を過ぎたもの）の抽出は日時の境界を確かめる.
 */
class UploadMapperTest extends MapperTestBase {

  @Autowired
  private UploadMapper uploadMapper;

  private long alice;
  private long bob;

  @BeforeEach
  void createUsers() {
    alice = data.insertUser("alice", "アリス");
    bob = data.insertUser("bob", "ボブ");
  }

  @Test
  void 記録すると件数が増え_用途はpostとavatar以外を拒否する() {
    uploadMapper.insert("posts/a.png", alice, "post");
    uploadMapper.insert("avatars/a.png", alice, "avatar");

    assertThat(data.count("uploads")).isEqualTo(2);
    assertThatThrownBy(() -> uploadMapper.insert("other/a.png", alice, "banner"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 同じキーは二重に記録できない() {
    uploadMapper.insert("posts/a.png", alice, "post");

    assertThatThrownBy(() -> uploadMapper.insert("posts/a.png", bob, "post"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 投稿に使えるのは本人がpost用にアップロードした未使用の画像だけ() {
    data.insertUpload("ok1", alice, "post", BASE);
    data.insertUpload("ok2", alice, "post", BASE);
    data.insertUpload("other-user", bob, "post", BASE);
    data.insertUpload("avatar", alice, "avatar", BASE);
    data.insertUpload("used", alice, "post", BASE);
    long postId = data.insertPost(alice, "使用済み", BASE);
    data.insertPostImage(postId, "used", 0);

    assertThat(uploadMapper.countAttachablePostImages(alice, List.of("ok1", "ok2"))).isEqualTo(2);
    assertThat(uploadMapper.countAttachablePostImages(alice, List.of("ok1", "other-user")))
        .as("他人の画像").isEqualTo(1);
    assertThat(uploadMapper.countAttachablePostImages(alice, List.of("ok1", "avatar")))
        .as("アイコン用の画像").isEqualTo(1);
    assertThat(uploadMapper.countAttachablePostImages(alice, List.of("ok1", "used")))
        .as("ほかの投稿で使用済み").isEqualTo(1);
    assertThat(uploadMapper.countAttachablePostImages(alice, List.of("ok1", "missing")))
        .as("アップロードしていない").isEqualTo(1);
  }

  @Test
  void アイコンに使えるのは本人がavatar用にアップロードした画像だけ() {
    data.insertUpload("avatar-alice", alice, "avatar", BASE);
    data.insertUpload("post-alice", alice, "post", BASE);
    data.insertUpload("avatar-bob", bob, "avatar", BASE);

    assertThat(uploadMapper.existsAvatar(alice, "avatar-alice")).isTrue();
    assertThat(uploadMapper.existsAvatar(alice, "post-alice")).isFalse();
    assertThat(uploadMapper.existsAvatar(alice, "avatar-bob")).isFalse();
    assertThat(uploadMapper.existsAvatar(alice, "missing")).isFalse();
  }

  @Test
  void 指定したキーの記録だけを削除する() {
    data.insertUpload("k1", alice, "post", BASE);
    data.insertUpload("k2", alice, "post", BASE);
    data.insertUpload("k3", alice, "post", BASE);

    assertThat(uploadMapper.deleteByKeys(List.of("k1", "k3", "missing"))).isEqualTo(2);

    assertThat(jdbcTemplate.queryForList("SELECT image_key FROM uploads", String.class))
        .containsExactly("k2");
  }

  @Test
  void 孤児画像は基準日時より前で投稿にもアイコンにも使われていないものを古い順に返す() {
    data.insertUpload("orphan-new", alice, "post", BASE.minusHours(2));
    data.insertUpload("orphan-old", bob, "avatar", BASE.minusHours(3));
    data.insertUpload("just-before", alice, "post", BASE.minusNanos(1000));
    data.insertUpload("at-boundary", alice, "post", BASE);
    data.insertUpload("used-in-post", alice, "post", BASE.minusHours(5));
    data.insertUpload("used-as-avatar", alice, "avatar", BASE.minusHours(5));
    long postId = data.insertPost(alice, "本文", BASE);
    data.insertPostImage(postId, "used-in-post", 0);
    data.setAvatar(alice, "used-as-avatar");

    assertThat(uploadMapper.findOrphanKeys(BASE, 100))
        .as("基準日時ちょうどは対象外（猶予時間内）")
        .containsExactly("orphan-old", "orphan-new", "just-before");
    assertThat(uploadMapper.findOrphanKeys(BASE, 2)).containsExactly("orphan-old", "orphan-new");
  }

  @Test
  void 孤児画像なら記録を削除し_使われていれば削除しない() {
    data.insertUpload("orphan", alice, "post", BASE);
    data.insertUpload("used-in-post", alice, "post", BASE);
    data.insertUpload("used-as-avatar", alice, "avatar", BASE);
    long postId = data.insertPost(alice, "本文", BASE);
    data.insertPostImage(postId, "used-in-post", 0);
    data.setAvatar(alice, "used-as-avatar");

    assertThat(uploadMapper.deleteIfOrphan("orphan")).isEqualTo(1);
    assertThat(uploadMapper.deleteIfOrphan("used-in-post")).isZero();
    assertThat(uploadMapper.deleteIfOrphan("used-as-avatar")).isZero();
    assertThat(uploadMapper.deleteIfOrphan("missing")).isZero();
    assertThat(data.count("uploads")).isEqualTo(2);
  }
}
