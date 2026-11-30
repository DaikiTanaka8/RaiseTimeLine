package com.raisetimeline.entity;

/**
 * post_images テーブルの 1 行のうち、表示に使う項目.
 */
public class PostImage {

  private Long postId;
  private String imageKey;
  private int sortOrder;

  public Long getPostId() {
    return postId;
  }

  public void setPostId(Long postId) {
    this.postId = postId;
  }

  public String getImageKey() {
    return imageKey;
  }

  public void setImageKey(String imageKey) {
    this.imageKey = imageKey;
  }

  public int getSortOrder() {
    return sortOrder;
  }

  public void setSortOrder(int sortOrder) {
    this.sortOrder = sortOrder;
  }
}
