package com.raisetimeline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.raisetimeline.mapper.RefreshTokenMapper;
import com.raisetimeline.security.JwtProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * RefreshTokenService の単体テスト（F02）. 時刻は Clock で固定する.
 *
 * <p>観点: DB には生のトークンではなく SHA-256 ハッシュだけを渡す・有効期限は 7 日・ローテーション（使ったら新しいトークンに替える）.
 */
@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

  private static final Instant NOW = Instant.parse("2026-11-01T12:00:00Z");
  private static final LocalDateTime NOW_UTC = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);

  @Mock
  private RefreshTokenMapper mapper;

  private RefreshTokenService service;

  @BeforeEach
  void setUp() {
    JwtProperties properties = new JwtProperties(
        "x".repeat(32), Duration.ofMinutes(15), Duration.ofDays(7),
        "access_token", "refresh_token", false);
    service = new RefreshTokenService(mapper, properties, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void 発行すると推測できないトークンを返し_DBにはハッシュと7日後の期限を保存する() {
    String token = service.issue(5);

    assertThat(token).matches("[A-Za-z0-9_-]{43}");
    ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
    verify(mapper).insert(eq(5L), hash.capture(), eq(NOW_UTC.plusDays(7)));
    assertThat(hash.getValue())
        .matches("[0-9a-f]{64}")
        .isEqualTo(RefreshTokenService.hash(token))
        .isNotEqualTo(token);
  }

  @Test
  void 発行するたびに違うトークンになる() {
    assertThat(service.issue(5)).isNotEqualTo(service.issue(5));
  }

  @Test
  void ハッシュはSHA256の16進表記() {
    assertThat(RefreshTokenService.hash("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"  "})
  void トークンがなければ再発行もログアウトも何もしない(String token) {
    assertThat(service.rotate(token)).isEmpty();
    service.revoke(token);

    verifyNoInteractions(mapper);
  }

  @Test
  void 有効なトークンなら古いトークンを消して同じユーザーに新しいトークンを発行する() {
    when(mapper.deleteValidReturningUserId(RefreshTokenService.hash("old"), NOW_UTC))
        .thenReturn(Optional.of(5L));

    RefreshTokenService.Rotation rotation = service.rotate("old").orElseThrow();

    assertThat(rotation.userId()).isEqualTo(5);
    assertThat(rotation.refreshToken()).isNotEqualTo("old");
    verify(mapper).insert(5L, RefreshTokenService.hash(rotation.refreshToken()),
        NOW_UTC.plusDays(7));
  }

  @Test
  void 期限切れや使用済みのトークンなら空で新しいトークンを発行しない() {
    when(mapper.deleteValidReturningUserId(anyString(), any())).thenReturn(Optional.empty());

    assertThat(service.rotate("used")).isEmpty();
    verify(mapper, never()).insert(anyLong(), anyString(), any());
  }

  @Test
  void ログアウトではトークンのハッシュで削除する() {
    service.revoke("token");

    verify(mapper).deleteByTokenHash(RefreshTokenService.hash("token"));
  }

  @Test
  void 期限切れトークンの一括削除は現在時刻を基準にし_削除件数を返す() {
    when(mapper.deleteExpired(NOW_UTC)).thenReturn(3);

    assertThat(service.deleteExpired()).isEqualTo(3);
  }
}
