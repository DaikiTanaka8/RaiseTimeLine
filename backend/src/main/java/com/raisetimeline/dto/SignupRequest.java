package com.raisetimeline.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/**
 * 新規登録のリクエスト（F01）.
 *
 * <p>email は小文字に、displayName は前後の空白を除いてから検証する. displayName の文字数は絵文字も 1 文字として数える.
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
    // 絵文字も 1 文字として数える（@Size は絵文字を 2 文字と数えるため使わない）. API 仕様書には最大 30 文字と載せる
    @MaxCodePoints(value = 30, message = "表示名は30文字以内で入力してください")
    @Schema(maxLength = 30)
    String displayName) {

  /** 入力の正規化. */
  public SignupRequest {
    email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    displayName = displayName == null ? null : displayName.strip();
  }
}
