package com.raisetimeline.entity;

import java.time.LocalDateTime;

/**
 * 投稿と投稿者（posts と users の結合結果）に、いいね数・コメント数・閲覧者がいいね済みかを加えたもの.
 * 一覧・詳細・作成結果の表示に使う. 日時は UTC.
 *
 * <p>投稿者のメールアドレスは本人以外に返さないため取得しない.
 */
public class PostWithAuthor {

  private Long id;
  private String body;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
  private String authorHandle;
  private String authorDisplayName;
  private String authorAvatarKey;
  private long likeCount;
  private long commentCount;
  private boolean likedByMe;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getBody() {
    return body;
  }

  public void setBody(String body) {
    this.body = body;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(LocalDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }

  public String getAuthorHandle() {
    return authorHandle;
  }

  public void setAuthorHandle(String authorHandle) {
    this.authorHandle = authorHandle;
  }

  public String getAuthorDisplayName() {
    return authorDisplayName;
  }

  public void setAuthorDisplayName(String authorDisplayName) {
    this.authorDisplayName = authorDisplayName;
  }

  public String getAuthorAvatarKey() {
    return authorAvatarKey;
  }

  public void setAuthorAvatarKey(String authorAvatarKey) {
    this.authorAvatarKey = authorAvatarKey;
  }

  public long getLikeCount() {
    return likeCount;
  }

  public void setLikeCount(long likeCount) {
    this.likeCount = likeCount;
  }

  public long getCommentCount() {
    return commentCount;
  }

  public void setCommentCount(long commentCount) {
    this.commentCount = commentCount;
  }

  public boolean isLikedByMe() {
    return likedByMe;
  }

  public void setLikedByMe(boolean likedByMe) {
    this.likedByMe = likedByMe;
  }
}
