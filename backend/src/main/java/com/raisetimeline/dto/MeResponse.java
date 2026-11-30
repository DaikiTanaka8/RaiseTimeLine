package com.raisetimeline.dto;

import com.raisetimeline.entity.User;

/**
 * ログイン中の自分自身の情報. email を含むので、本人への応答以外では使わない.
 */
public record MeResponse(
    String handle,
    String displayName,
    String email,
    String bio,
    String avatarUrl) {

  /**
   * User から作る.
   *
   * @param avatarUrl アイコンの署名付き URL. 未設定は null
   */
  public static MeResponse from(User user, String avatarUrl) {
    return new MeResponse(
        user.getHandle(), user.getDisplayName(), user.getEmail(), user.getBio(), avatarUrl);
  }
}
