package com.raisetimeline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import com.raisetimeline.IntegrationTestBase;
import com.raisetimeline.dto.SignupRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 登録とリフレッシュトークンの発行が 1 つのトランザクションで行われること.
 * （モックを使うため Spring コンテキストが別になるので、AuthControllerTest とはクラスを分ける）
 */
class AuthServiceTransactionTest extends IntegrationTestBase {

  @Autowired
  private AuthService authService;

  @MockitoBean
  private RefreshTokenService refreshTokenService;

  @Test
  void リフレッシュトークンの発行に失敗したらユーザーも登録されない() {
    when(refreshTokenService.issue(anyLong())).thenThrow(new IllegalStateException("発行失敗"));

    assertThatThrownBy(() -> authService.signup(
        new SignupRequest("taro@example.com", "password1", "taro", "太郎")))
        .isInstanceOf(IllegalStateException.class);

    Integer users = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
    assertThat(users).isZero();
  }
}
