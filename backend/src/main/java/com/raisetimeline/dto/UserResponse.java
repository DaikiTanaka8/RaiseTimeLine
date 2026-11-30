package com.raisetimeline.dto;

import com.raisetimeline.entity.UserProfile;
import java.time.Instant;
import java.time.ZoneOffset;

/**
 * ユーザー（docs/API設計.md の User）. <b>email は含めない</b>（本人のプロフィールでも返さない）.
 *
 * @param followingCount このユーザーがフォローしている人数
 * @param followerCount このユーザーのフォロワー数
 * @param followedByMe リクエストしたユーザー自身がフォロー済みか（自分自身なら false）
 * @param createdAt 登録日時
 */
public record UserResponse(
    String handle,
    String displayName,
    String bio,
    String avatarUrl,
    long followingCount,
    long followerCount,
    boolean followedByMe,
    Instant createdAt) {

  /** DB の日時は UTC. avatarUrl は画像機能（F12）ができるまで常に null. */
  public static UserResponse from(UserProfile user) {
    return new UserResponse(
        user.getHandle(),
        user.getDisplayName(),
        user.getBio(),
        null,
        user.getFollowingCount(),
        user.getFollowerCount(),
        user.isFollowedByMe(),
        user.getCreatedAt().toInstant(ZoneOffset.UTC));
  }
}
