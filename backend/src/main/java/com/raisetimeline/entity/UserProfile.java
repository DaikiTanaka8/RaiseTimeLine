package com.raisetimeline.entity;

import java.time.LocalDateTime;

/**
 * プロフィール表示用のユーザー（F03・F14・F15）. users の 1 行に、フォロー数・フォロワー数・閲覧者がフォロー済みかを加えたもの.
 * 日時は UTC.
 *
 * <p>メールアドレス・パスワードハッシュは本人以外に返さないため取得しない.
 */
public class UserProfile {

  private Long id;
  private String handle;
  private String displayName;
  private String bio;
  private String avatarKey;
  private LocalDateTime createdAt;
  private long followingCount;
  private long followerCount;
  private boolean followedByMe;
  /** フォロー・フォロワー一覧でのみ設定する（フォローした日時. カーソルに使う）. */
  private LocalDateTime followedAt;
  /** ユーザー検索（F15）でのみ設定する（一致の強さの順位. カーソルに使う）. */
  private int matchRank;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getHandle() {
    return handle;
  }

  public void setHandle(String handle) {
    this.handle = handle;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  public String getBio() {
    return bio;
  }

  public void setBio(String bio) {
    this.bio = bio;
  }

  public String getAvatarKey() {
    return avatarKey;
  }

  public void setAvatarKey(String avatarKey) {
    this.avatarKey = avatarKey;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public long getFollowingCount() {
    return followingCount;
  }

  public void setFollowingCount(long followingCount) {
    this.followingCount = followingCount;
  }

  public long getFollowerCount() {
    return followerCount;
  }

  public void setFollowerCount(long followerCount) {
    this.followerCount = followerCount;
  }

  public boolean isFollowedByMe() {
    return followedByMe;
  }

  public void setFollowedByMe(boolean followedByMe) {
    this.followedByMe = followedByMe;
  }

  public LocalDateTime getFollowedAt() {
    return followedAt;
  }

  public void setFollowedAt(LocalDateTime followedAt) {
    this.followedAt = followedAt;
  }

  public int getMatchRank() {
    return matchRank;
  }

  public void setMatchRank(int matchRank) {
    this.matchRank = matchRank;
  }
}
