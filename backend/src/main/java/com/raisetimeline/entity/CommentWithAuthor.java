package com.raisetimeline.entity;

import java.time.LocalDateTime;

/**
 * コメントとコメントした人（comments と users の結合結果）. 一覧・作成・編集結果の表示に使う. 日時は UTC.
 *
 * <p>コメントした人のメールアドレスは本人以外に返さないため取得しない.
 */
public class CommentWithAuthor {

  private Long id;
  private String body;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
  private String authorHandle;
  private String authorDisplayName;
  private String authorAvatarKey;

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
}
