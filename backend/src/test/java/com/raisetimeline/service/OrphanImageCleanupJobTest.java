package com.raisetimeline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.raisetimeline.IntegrationTestBase;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/** F12: 投稿にもアイコンにも使われないまま 24 時間経った画像だけを掃除する. */
class OrphanImageCleanupJobTest extends IntegrationTestBase {

  @Autowired
  private OrphanImageCleanupJob job;

  @Test
  void 使われないまま24時間以上経った画像だけをS3と記録から削除する() {
    long alice = insertUser("alice", "アリス");
    String oldOrphan = uploadImage(alice, "post");
    String oldAvatarOrphan = uploadImage(alice, "avatar");
    String newOrphan = uploadImage(alice, "post");
    String oldInPost = uploadImage(alice, "post");
    String oldAvatar = uploadImage(alice, "avatar");
    for (String key : new String[] {oldOrphan, oldAvatarOrphan, oldInPost, oldAvatar}) {
      ageUpload(key, 25);
    }
    ageUpload(newOrphan, 23);
    long postId = insertPost(alice, "", LocalDateTime.now(ZoneOffset.UTC));
    jdbcTemplate.update(
        "INSERT INTO post_images (post_id, image_key, sort_order) VALUES (?, ?, 0)",
        postId, oldInPost);
    jdbcTemplate.update("UPDATE users SET avatar_key = ? WHERE id = ?", oldAvatar, alice);

    assertThat(job.cleanup()).isEqualTo(2);

    assertThat(existsInS3(oldOrphan)).isFalse();
    assertThat(existsInS3(oldAvatarOrphan)).isFalse();
    assertThat(existsInS3(newOrphan)).isTrue();
    assertThat(existsInS3(oldInPost)).isTrue();
    assertThat(existsInS3(oldAvatar)).isTrue();
    assertThat(jdbcTemplate.queryForList("SELECT image_key FROM uploads", String.class))
        .containsExactlyInAnyOrder(newOrphan, oldInPost, oldAvatar);

    // 2 回目は何も消さない
    assertThat(job.cleanup()).isZero();
  }

  @Test
  void 使われている画像の記録はDBの制約でも削除できない() {
    long alice = insertUser("alice", "アリス");
    String avatar = uploadImage(alice, "avatar");
    jdbcTemplate.update("UPDATE users SET avatar_key = ? WHERE id = ?", avatar, alice);

    assertThatThrownBy(() ->
            jdbcTemplate.update("DELETE FROM uploads WHERE image_key = ?", avatar))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private void ageUpload(String key, int hours) {
    jdbcTemplate.update("UPDATE uploads SET created_at = ? WHERE image_key = ?",
        Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC).minusHours(hours)), key);
  }
}
