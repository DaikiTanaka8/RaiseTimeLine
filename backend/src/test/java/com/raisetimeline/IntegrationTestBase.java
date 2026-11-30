package com.raisetimeline;

import com.raisetimeline.security.JwtService;
import jakarta.servlet.http.Cookie;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * DB を使う結合テストの共通設定. 設定をそろえて Spring コンテキストとコンテナを共有する.
 * 各テストの前に users を空にする（投稿・コメント・いいねなども CASCADE で消える）.
 *
 * <p>テストデータの登録とログイン Cookie の作成もここにまとめる.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTestBase {

  @Autowired
  protected JdbcTemplate jdbcTemplate;

  @Autowired
  protected JwtService jwtService;

  @BeforeEach
  void cleanDatabase() {
    jdbcTemplate.execute("TRUNCATE TABLE users RESTART IDENTITY CASCADE");
  }

  protected long insertUser(String handle, String displayName) {
    return jdbcTemplate.queryForObject("""
        INSERT INTO users (email, password_hash, handle, display_name)
        VALUES (?, 'x', ?, ?) RETURNING id
        """, Long.class, handle + "@example.com", handle, displayName);
  }

  protected long insertPost(long userId, String body, LocalDateTime createdAt) {
    Timestamp at = Timestamp.valueOf(createdAt);
    return jdbcTemplate.queryForObject("""
        INSERT INTO posts (user_id, body, created_at, updated_at)
        VALUES (?, ?, ?, ?) RETURNING id
        """, Long.class, userId, body, at, at);
  }

  protected void insertFollow(long followerId, long followeeId, LocalDateTime createdAt) {
    jdbcTemplate.update("""
        INSERT INTO follows (follower_id, followee_id, created_at) VALUES (?, ?, ?)
        """, followerId, followeeId, Timestamp.valueOf(createdAt));
  }

  /** そのユーザーとしてログインしたときのアクセストークン Cookie. */
  protected Cookie accessCookie(long userId) {
    return new Cookie("access_token", jwtService.issue(userId));
  }
}
