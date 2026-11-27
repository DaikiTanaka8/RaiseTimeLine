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

  /** User から作る. avatarUrl は画像機能（F12）ができるまで常に null. */
  public static MeResponse from(User user) {
    return new MeResponse(
        user.getHandle(), user.getDisplayName(), user.getEmail(), user.getBio(), null);
  }
}
