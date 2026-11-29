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
   * <p>画像（F12）・いいね（F11）・コメント（F09）は未実装のため、画像は空、件数は 0、likedByMe は false.
   * 各機能の実装時に、一覧の投稿分をまとめて取得した値に置き換える.
   * avatarUrl も画像機能ができるまで常に null.
   */
  public static PostResponse from(PostWithAuthor post) {
    return new PostResponse(
        post.getId(),
        post.getBody(),
        List.of(),
        new Author(post.getAuthorHandle(), post.getAuthorDisplayName(), null),
        post.getCreatedAt().toInstant(ZoneOffset.UTC),
        post.getUpdatedAt().isAfter(post.getCreatedAt()),
        0,
        0,
        false);
  }
}
