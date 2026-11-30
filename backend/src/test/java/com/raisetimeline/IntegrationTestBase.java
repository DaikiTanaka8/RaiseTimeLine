package com.raisetimeline;

import com.raisetimeline.security.JwtService;
import com.raisetimeline.service.ImageService;
import jakarta.servlet.http.Cookie;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * DB を使う結合テストの共通設定. 設定をそろえて Spring コンテキストとコンテナを共有する.
 * 各テストの前に users を空にする（投稿・コメント・いいね・アップロードの記録なども CASCADE で消える）.
 * S3（S3Mock）の画像はキーが UUID で重ならないため消さない.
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

  @Autowired
  protected ImageService imageService;

  @Autowired
  protected S3Client s3Client;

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

  /** 先頭が PNG のマジックナンバーで、全体が size バイトのデータ. */
  protected static byte[] pngBytes(int size) {
    byte[] data = new byte[size];
    Arrays.fill(data, (byte) 1);
    byte[] signature = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    System.arraycopy(signature, 0, data, 0, signature.length);
    return data;
  }

  /** 画像を 1 枚アップロードしてキーを返す（POST /images と同じ処理）. purpose は post / avatar. */
  protected String uploadImage(long userId, String purpose) {
    MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", pngBytes(100));
    return imageService.upload(userId, file, purpose).imageKey();
  }

  /** S3 に画像があるか. */
  protected boolean existsInS3(String key) {
    try {
      s3Client.headObject(r -> r.bucket(TestcontainersConfiguration.BUCKET).key(key));
      return true;
    } catch (S3Exception e) {
      if (e.statusCode() == 404) {
        return false;
      }
      throw e;
    }
  }

  /** そのユーザーとしてログインしたときのアクセストークン Cookie. */
  protected Cookie accessCookie(long userId) {
    return new Cookie("access_token", jwtService.issue(userId));
  }
}
