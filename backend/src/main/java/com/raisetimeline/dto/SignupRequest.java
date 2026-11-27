package com.raisetimeline.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/**
 * 新規登録のリクエスト（F01）.
 *
 * <p>email は小文字に、displayName は前後の空白を除いてから検証する.
 * パスワードは BCrypt の 72 バイト制限を超えないよう半角英数記号に限定する.
 */
public record SignupRequest(
    @NotBlank(message = "メールアドレスを入力してください")
    @Email(message = "メールアドレスの形式が正しくありません")
    @Size(max = 254, message = "メールアドレスは254文字以内で入力してください")
    String email,

    @NotBlank(message = "パスワードを入力してください")
    @Pattern(
        regexp = "^(?=.*[A-Za-z])(?=.*[0-9])[\\x21-\\x7E]{8,72}$",
        message = "パスワードは8〜72文字の半角英数記号で、英字と数字をそれぞれ1文字以上含めてください")
    String password,

    @NotBlank(message = "IDを入力してください")
    @Pattern(
        regexp = "^[A-Za-z0-9_]{3,15}$",
        message = "IDは3〜15文字の半角英数字と_で入力してください")
    String handle,

    @NotBlank(message = "表示名を入力してください")
    @Size(max = 30, message = "表示名は30文字以内で入力してください")
    String displayName) {

  /** 入力の正規化. */
  public SignupRequest {
    email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    displayName = displayName == null ? null : displayName.strip();
  }
}
