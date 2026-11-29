package com.raisetimeline.service;

import com.raisetimeline.exception.BadRequestException;

/**
 * タイムラインのタブ（F07）.
 */
public enum TimelineTab {
  /** 全ユーザーの投稿. */
  ALL,
  /** 自分とフォロー中ユーザーの投稿（R11）. */
  FOLLOWING;

  /**
   * クエリパラメータの値（all / following）から決める.
   *
   * @throws BadRequestException それ以外の値
   */
  public static TimelineTab parse(String value) {
    return switch (value) {
      case "all" -> ALL;
      case "following" -> FOLLOWING;
      case null, default -> throw BadRequestException.invalidParameter();
    };
  }

  public boolean isFollowing() {
    return this == FOLLOWING;
  }
}
