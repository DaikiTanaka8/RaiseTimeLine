package com.raisetimeline.dto;

/**
 * プロフィール更新のリクエスト（F04）. 検証は UserService で行う.
 *
 * <p>表示名・自己紹介は改行を \n にそろえ、前後の空白を除く. 未指定は空文字として扱う.
 * 更新するユーザーはログイン情報から決めるため、handle などの項目は受け取らない（handle・メールは変更不可）.
 *
 * @param avatarKey POST /images が返した画像キー. 未指定（null）はアイコンを変更しない
 * @param removeAvatar true なら既定のアイコンに戻す
 */
public record UpdateProfileRequest(
    String displayName, String bio, String avatarKey, Boolean removeAvatar) {

  /** 入力の正規化. */
  public UpdateProfileRequest {
    displayName = normalize(displayName);
    bio = normalize(bio);
  }

  public boolean shouldRemoveAvatar() {
    return Boolean.TRUE.equals(removeAvatar);
  }

  private static String normalize(String value) {
    return value == null ? "" : value.replaceAll("\\r\\n?", "\n").strip();
  }
}
