package com.raisetimeline;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * テストデータを SQL で直接登録する. 結合テスト（{@link IntegrationTestBase}）と
 * Mapper テスト（{@link MapperTestBase}）で共有する.
 *
 * <p>テスト対象の Mapper を使わずに登録することで、「登録した内容を Mapper が正しく読めるか」を独立して確かめられる.
 * 日時は UTC として扱う（DB の列も UTC）.
 */
public class TestDataHelper {

  private final JdbcTemplate jdbcTemplate;

  public TestDataHelper(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  /** メールアドレスは handle@example.com（小文字）. パスワードのハッシュはダミー. */
  public long insertUser(String handle, String displayName) {
    return jdbcTemplate.queryForObject("""
        INSERT INTO users (email, password_hash, handle, display_name)
        VALUES (?, 'x', ?, ?) RETURNING id
        """, Long.class, handle.toLowerCase() + "@example.com", handle, displayName);
  }

  /** 登録日時を指定する（検索・新着ユーザーの並び順の確認用）. */
  public long insertUser(String handle, String displayName, LocalDateTime createdAt) {
    Timestamp at = Timestamp.valueOf(createdAt);
    return jdbcTemplate.queryForObject("""
        INSERT INTO users (email, password_hash, handle, display_name, created_at, updated_at)
        VALUES (?, 'x', ?, ?, ?, ?) RETURNING id
        """, Long.class, handle.toLowerCase() + "@example.com", handle, displayName, at, at);
  }

  public long insertPost(long userId, String body, LocalDateTime createdAt) {
    Timestamp at = Timestamp.valueOf(createdAt);
    return jdbcTemplate.queryForObject("""
        INSERT INTO posts (user_id, body, created_at, updated_at)
        VALUES (?, ?, ?, ?) RETURNING id
        """, Long.class, userId, body, at, at);
  }

  public long insertComment(long postId, long userId, String body, LocalDateTime createdAt) {
    Timestamp at = Timestamp.valueOf(createdAt);
    return jdbcTemplate.queryForObject("""
        INSERT INTO comments (post_id, user_id, body, created_at, updated_at)
        VALUES (?, ?, ?, ?, ?) RETURNING id
        """, Long.class, postId, userId, body, at, at);
  }

  public void insertLike(long userId, long postId) {
    jdbcTemplate.update("INSERT INTO likes (user_id, post_id) VALUES (?, ?)", userId, postId);
  }

  public void insertFollow(long followerId, long followeeId, LocalDateTime createdAt) {
    jdbcTemplate.update("""
        INSERT INTO follows (follower_id, followee_id, created_at) VALUES (?, ?, ?)
        """, followerId, followeeId, Timestamp.valueOf(createdAt));
  }

  /** アップロードの記録（S3 には保存しない）. purpose は post / avatar. */
  public void insertUpload(String key, long userId, String purpose, LocalDateTime createdAt) {
    jdbcTemplate.update("""
        INSERT INTO uploads (image_key, user_id, purpose, created_at) VALUES (?, ?, ?, ?)
        """, key, userId, purpose, Timestamp.valueOf(createdAt));
  }

  /** 投稿に画像を添付する. 先に {@link #insertUpload} で記録しておくこと（FK）. */
  public void insertPostImage(long postId, String key, int sortOrder) {
    jdbcTemplate.update("""
        INSERT INTO post_images (post_id, image_key, sort_order) VALUES (?, ?, ?)
        """, postId, key, sortOrder);
  }

  /** アイコンを設定する. 先に {@link #insertUpload} で記録しておくこと（FK）. */
  public void setAvatar(long userId, String key) {
    jdbcTemplate.update("UPDATE users SET avatar_key = ? WHERE id = ?", key, userId);
  }

  /** テーブルの行数. */
  public long count(String table) {
    return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Long.class);
  }
}
