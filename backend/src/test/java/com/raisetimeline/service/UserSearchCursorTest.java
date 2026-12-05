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

class UserSearchCursorTest {

  @Test
  void 文字列にして戻すと同じ位置になる() {
    UserSearchCursor cursor =
        new UserSearchCursor(2, LocalDateTime.of(2026, 12, 1, 12, 0, 0, 123_456_000), 101);
    assertThat(UserSearchCursor.decode(cursor.encode())).isEqualTo(cursor);
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "1,2026-12-01T12:00,abc",
      "3,2026-12-01T12:00,1",
      "-1,2026-12-01T12:00,1",
      "x,2026-12-01T12:00,1",
      "1,not-a-date,1",
      "2026-12-01T12:00,1",
      "1,2026-12-01T12:00,1,1"})
  void 中身が正しくなければ400の例外(String raw) {
    String value = Base64.getUrlEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> UserSearchCursor.decode(value))
        .isInstanceOf(BadRequestException.class);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "!!!"})
  void Base64として正しくなければ400の例外(String value) {
    assertThatThrownBy(() -> UserSearchCursor.decode(value))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  void 長すぎる値は400の例外() {
    assertThatThrownBy(() -> UserSearchCursor.decode("A".repeat(101)))
        .isInstanceOf(BadRequestException.class);
  }
}
