package com.raisetimeline.service;

import com.raisetimeline.exception.ImageException;

/**
 * 画像の用途（F12）. 用途ごとに S3 キーのプレフィックスを分け、投稿画像は投稿に、アイコンはアイコンにだけ使える.
 */
public enum ImagePurpose {
  /** 投稿の添付画像. キーは posts/{yyyy}/{mm}/{uuid}.{ext}. */
  POST("post"),
  /** アイコン. キーは avatars/{userId}/{uuid}.{ext}. */
  AVATAR("avatar");

  private final String value;

  ImagePurpose(String value) {
    this.value = value;
  }

  /** API・DB（uploads.purpose）での値. */
  public String value() {
    return value;
  }

  /**
   * API の値（post / avatar）から変換する.
   *
   * @throws ImageException 対応しない値
   */
  public static ImagePurpose parse(String value) {
    for (ImagePurpose purpose : values()) {
      if (purpose.value.equals(value)) {
        return purpose;
      }
    }
    throw ImageException.invalidPurpose();
  }
}
