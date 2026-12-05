package com.raisetimeline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.raisetimeline.exception.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class PostCursorTest {

  @Test
  void 文字列にして戻すと同じ位置になる() {
    PostCursor cursor = new PostCursor(LocalDateTime.of(2026, 11, 24, 12, 0, 0, 123_456_000), 101);
    assertThat(PostCursor.decode(cursor.encode())).isEqualTo(cursor);
  }

  @Test
  void 秒が0の日時でも戻せる() {
    PostCursor cursor = new PostCursor(LocalDateTime.of(2026, 11, 24, 12, 0), 1);
    assertThat(PostCursor.decode(cursor.encode())).isEqualTo(cursor);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "!!!", "Zm9vYmFy", "dGVzdCwx"})
  void 形式が正しくなければ400の例外(String value) {
    assertThatThrownBy(() -> PostCursor.decode(value)).isInstanceOf(BadRequestException.class);
  }

  @Test
  void IDが数値でなければ400の例外() {
    String value = Base64.getUrlEncoder().encodeToString(
        "2026-11-24T12:00,abc".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> PostCursor.decode(value)).isInstanceOf(BadRequestException.class);
  }

  @Test
  void 長すぎる値は400の例外() {
    assertThatThrownBy(() -> PostCursor.decode("A".repeat(101)))
        .isInstanceOf(BadRequestException.class);
  }
}
