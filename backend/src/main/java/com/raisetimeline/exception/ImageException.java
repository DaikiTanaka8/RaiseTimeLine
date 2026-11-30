package com.raisetimeline.exception;

import org.springframework.http.HttpStatus;

/**
 * 画像アップロード（F12）のエラー. 画面に出すメッセージをそのまま返す.
 */
public class ImageException extends RuntimeException {

  private final HttpStatus status;
  private final String code;

  private ImageException(HttpStatus status, String code, String message, Throwable cause) {
    super(message, cause);
    this.status = status;
    this.code = code;
  }

  /** ファイルがない・空（400）. */
  public static ImageException required() {
    return new ImageException(
        HttpStatus.BAD_REQUEST, "IMAGE_REQUIRED", "画像を選択してください", null);
  }

  /** purpose が post・avatar 以外（400）. */
  public static ImageException invalidPurpose() {
    return new ImageException(
        HttpStatus.BAD_REQUEST, "INVALID_IMAGE_PURPOSE", "画像の用途が不正です", null);
  }

  /** 5MB 超（413）. */
  public static ImageException tooLarge() {
    return new ImageException(
        HttpStatus.CONTENT_TOO_LARGE, "IMAGE_TOO_LARGE", "画像は5MB以下にしてください", null);
  }

  /** jpeg・png・gif・webp 以外（415）. 中身で判定する. */
  public static ImageException unsupportedType() {
    return new ImageException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_IMAGE_TYPE",
        "jpeg・png・gif・webp のみ使えます", null);
  }

  /** S3 への保存に失敗した（500）. */
  public static ImageException uploadFailed(Throwable cause) {
    return new ImageException(HttpStatus.INTERNAL_SERVER_ERROR, "IMAGE_UPLOAD_FAILED",
        "アップロードに失敗しました。もう一度お試しください", cause);
  }

  public HttpStatus getStatus() {
    return status;
  }

  public String getCode() {
    return code;
  }
}
