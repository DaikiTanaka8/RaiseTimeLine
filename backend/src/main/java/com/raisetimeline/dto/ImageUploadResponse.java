package com.raisetimeline.dto;

/**
 * 画像アップロードの結果（F12）.
 *
 * @param imageKey 投稿（imageKeys）・プロフィール更新（avatarKey）で指定するキー
 * @param url プレビュー用の署名付き URL
 */
public record ImageUploadResponse(String imageKey, String url) {
}
