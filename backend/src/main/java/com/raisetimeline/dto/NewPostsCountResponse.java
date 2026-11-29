package com.raisetimeline.dto;

/**
 * タイムラインの新着件数（F07）.
 *
 * @param count since より新しい自分以外の投稿の件数（最大 100）
 */
public record NewPostsCountResponse(int count) {
}
