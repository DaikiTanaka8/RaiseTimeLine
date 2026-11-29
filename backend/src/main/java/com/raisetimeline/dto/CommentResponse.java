package com.raisetimeline.dto;

import com.raisetimeline.entity.CommentWithAuthor;
import java.time.Instant;
import java.time.ZoneOffset;

/**
 * コメント（docs/API設計.md の Comment）.
 *
 * @param author コメントした人. 形は投稿の author と同じ（email は含めない）
 * @param edited 作成後に編集されたか（R08）
 */
public record CommentResponse(
    long id,
    String body,
    PostResponse.Author author,
    Instant createdAt,
    boolean edited) {

  /** DB の日時は UTC. avatarUrl は画像機能（F12）ができるまで常に null. */
  public static CommentResponse from(CommentWithAuthor comment) {
    return new CommentResponse(
        comment.getId(),
        comment.getBody(),
        new PostResponse.Author(comment.getAuthorHandle(), comment.getAuthorDisplayName(), null),
        comment.getCreatedAt().toInstant(ZoneOffset.UTC),
        comment.getUpdatedAt().isAfter(comment.getCreatedAt()));
  }
}
