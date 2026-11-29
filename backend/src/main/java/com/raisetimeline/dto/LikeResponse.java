package com.raisetimeline.dto;

/**
 * いいね・解除の結果（F11）.
 *
 * @param likeCount 全ユーザー分のいいね数
 * @param likedByMe リクエストしたユーザー自身がいいね済みか
 */
public record LikeResponse(long likeCount, boolean likedByMe) {
}
