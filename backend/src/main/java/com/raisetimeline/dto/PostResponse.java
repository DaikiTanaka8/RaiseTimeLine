package com.raisetimeline.dto;

import com.raisetimeline.entity.PostWithAuthor;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 投稿（docs/API設計.md の Post）.
 *
 * <p><b>閲覧数・インプレッションの項目は持たない</b>（差別化ポイント）.
 *
 * @param edited 作成後に編集されたか（R08）
 * @param likeCount 全ユーザー分のいいね数
 * @param commentCount 全ユーザー分のコメント数
 * @param likedByMe リクエストしたユーザー自身がいいね済みか
 */
public record PostResponse(
    long id,
    String body,
    List<Image> images,
    Author author,
    Instant createdAt,
    boolean edited,
    long likeCount,
    long commentCount,
    boolean likedByMe) {

  /** 投稿者. email は含めない. */
  public record Author(String handle, String displayName, String avatarUrl) {
  }

  /** 添付画像. url は署名付き URL. */
  public record Image(String url, int sortOrder) {
  }

  /**
   * 投稿と投稿者から作る. DB の日時は UTC.
   *
   * @param images 表示順に並べた添付画像
   * @param authorAvatarUrl 投稿者のアイコンの署名付き URL. 未設定は null
   */
  public static PostResponse from(PostWithAuthor post, List<Image> images, String authorAvatarUrl) {
    return new PostResponse(
        post.getId(),
        post.getBody(),
        List.copyOf(images),
        new Author(post.getAuthorHandle(), post.getAuthorDisplayName(), authorAvatarUrl),
        post.getCreatedAt().toInstant(ZoneOffset.UTC),
        post.getUpdatedAt().isAfter(post.getCreatedAt()),
        post.getLikeCount(),
        post.getCommentCount(),
        post.isLikedByMe());
  }
}
