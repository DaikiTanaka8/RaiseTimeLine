package com.raisetimeline.dto;

/**
 * フォロー／解除の結果（F13）.
 *
 * @param followedByMe 操作後に自分がフォローしているか
 * @param followerCount 対象ユーザーのフォロワー数（他の人のフォローも含む最新の値）
 */
public record FollowResponse(boolean followedByMe, long followerCount) {
}
