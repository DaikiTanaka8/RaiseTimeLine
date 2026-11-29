package com.raisetimeline.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

  private static final String SECRET = "test-only-dummy-secret-do-not-use-in-production-0123456789";
  private static final Instant NOW = Instant.parse("2026-11-27T00:00:00Z");

  private static JwtService serviceAt(Instant now, String secret) {
    var props = new JwtProperties(
        secret, Duration.ofMinutes(15), Duration.ofDays(7), "access_token", "refresh_token", false);
    return new JwtService(props, Clock.fixed(now, ZoneOffset.UTC));
  }

  @Test
  void 発行したトークンからユーザーIDを取り出せる() {
    JwtService service = serviceAt(NOW, SECRET);

    assertThat(service.parseUserId(service.issue(42L))).contains(42L);
  }

  @Test
  void 有効期限の15分を過ぎたトークンは無効() {
    String token = serviceAt(NOW, SECRET).issue(42L);

    assertThat(serviceAt(NOW.plus(Duration.ofMinutes(14)), SECRET).parseUserId(token))
        .contains(42L);
    assertThat(serviceAt(NOW.plus(Duration.ofMinutes(15)).plusSeconds(1), SECRET)
        .parseUserId(token)).isEmpty();
  }

  @Test
  void 別の鍵で署名されたトークンは無効() {
    String token = serviceAt(NOW, SECRET.replace('0', 'x')).issue(42L);

    assertThat(serviceAt(NOW, SECRET).parseUserId(token)).isEmpty();
  }

  @Test
  void 形式が不正なトークンは無効() {
    JwtService service = serviceAt(NOW, SECRET);

    assertThat(service.parseUserId("not-a-jwt")).isEmpty();
    assertThat(service.parseUserId("")).isEmpty();
  }

  @Test
  void 署名なし_alg_noneのトークンは無効() {
    // {"alg":"none"}.{"sub":"42"}.
    String unsigned = "eyJhbGciOiJub25lIn0.eyJzdWIiOiI0MiJ9.";

    assertThat(serviceAt(NOW, SECRET).parseUserId(unsigned)).isEmpty();
  }

  @Test
  void 秘密鍵が未設定または32バイト未満なら起動時にエラー() {
    assertThatThrownBy(() -> serviceAt(NOW, "")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> serviceAt(NOW, null)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> serviceAt(NOW, "short-secret"))
        .isInstanceOf(IllegalStateException.class);
  }
}
