package com.raisetimeline.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.raisetimeline.MapperTestBase;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * RefreshTokenMapper の SQL を PostgreSQL で確かめる（F02）.
 *
 * <p>観点（状態遷移）: 発行 → 使用（削除して持ち主を返す） → 再使用は不可. 期限切れは使えない（期限ちょうども不可）.
 * DELETE ... RETURNING は PostgreSQL 固有の構文のため、本物の PostgreSQL で確かめる.
 */
class RefreshTokenMapperTest extends MapperTestBase {

  private static final String HASH_A = "a".repeat(64);
  private static final String HASH_B = "b".repeat(64);
  private static final String HASH_C = "c".repeat(64);

  @Autowired
  private RefreshTokenMapper mapper;

  private long alice;

  @BeforeEach
  void createUser() {
    alice = data.insertUser("alice", "アリス");
  }

  @Test
  void 有効なトークンは1回だけ使え_2回目は空になる() {
    mapper.insert(alice, HASH_A, BASE.plusDays(7));

    assertThat(mapper.deleteValidReturningUserId(HASH_A, BASE)).contains(alice);
    assertThat(mapper.deleteValidReturningUserId(HASH_A, BASE)).isEmpty();
    assertThat(data.count("refresh_tokens")).isZero();
  }

  @Test
  void 期限切れや期限ちょうどのトークンは使えず_行も消さない() {
    LocalDateTime expiresAt = BASE.plusDays(7);
    mapper.insert(alice, HASH_A, expiresAt);

    assertThat(mapper.deleteValidReturningUserId(HASH_A, expiresAt)).isEmpty();
    assertThat(mapper.deleteValidReturningUserId(HASH_A, expiresAt.plusSeconds(1))).isEmpty();
    assertThat(data.count("refresh_tokens")).isEqualTo(1);
    assertThat(mapper.deleteValidReturningUserId(HASH_A, expiresAt.minusNanos(1000)))
        .as("期限の直前なら使える").contains(alice);
  }

  @Test
  void 知らないトークンは空() {
    mapper.insert(alice, HASH_A, BASE.plusDays(7));

    assertThat(mapper.deleteValidReturningUserId(HASH_B, BASE)).isEmpty();
    assertThat(data.count("refresh_tokens")).isEqualTo(1);
  }

  @Test
  void 同じハッシュは二重に登録できない() {
    mapper.insert(alice, HASH_A, BASE.plusDays(7));

    assertThatThrownBy(() -> mapper.insert(alice, HASH_A, BASE.plusDays(7)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void ログアウトでは期限に関係なく指定したトークンだけを消す() {
    mapper.insert(alice, HASH_A, BASE.minusDays(1));
    mapper.insert(alice, HASH_B, BASE.plusDays(7));

    assertThat(mapper.deleteByTokenHash(HASH_A)).isEqualTo(1);
    assertThat(mapper.deleteByTokenHash(HASH_A)).isZero();
    assertThat(data.count("refresh_tokens")).isEqualTo(1);
  }

  @Test
  void 期限切れの一括削除は期限が基準日時以前のものだけを消す() {
    mapper.insert(alice, HASH_A, BASE.minusSeconds(1));
    mapper.insert(alice, HASH_B, BASE);
    mapper.insert(alice, HASH_C, BASE.plusSeconds(1));

    assertThat(mapper.deleteExpired(BASE)).isEqualTo(2);
    assertThat(mapper.deleteValidReturningUserId(HASH_C, BASE)).contains(alice);
  }

  @Test
  void ユーザーを削除するとトークンも削除される() {
    mapper.insert(alice, HASH_A, BASE.plusDays(7));

    jdbcTemplate.update("DELETE FROM users WHERE id = ?", alice);

    assertThat(data.count("refresh_tokens")).isZero();
  }
}
