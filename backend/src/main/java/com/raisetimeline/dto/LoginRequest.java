package com.raisetimeline.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.Locale;

/**
 * ログインのリクエスト（F02）. email は小文字に正規化して照合する.
 */
public record LoginRequest(
    @NotBlank(message = "メールアドレスを入力してください")
    String email,

    @NotBlank(message = "パスワードを入力してください")
    String password) {

  /** 入力の正規化. */
  public LoginRequest {
    email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
  }
}
