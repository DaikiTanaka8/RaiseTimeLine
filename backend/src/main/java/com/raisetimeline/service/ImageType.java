package com.raisetimeline.service;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

/**
 * 受け付ける画像の形式（F12）. 拡張子やリクエストの Content-Type は信用せず、ファイル先頭のバイト（マジックナンバー）で判定する.
 */
public enum ImageType {
  JPEG("image/jpeg", "jpg"),
  PNG("image/png", "png"),
  GIF("image/gif", "gif"),
  WEBP("image/webp", "webp");

  private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
  private static final byte[] PNG_SIGNATURE =
      {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
  private static final byte[] GIF87A = "GIF87a".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] GIF89A = "GIF89a".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] RIFF = "RIFF".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] WEBP_MARK = "WEBP".getBytes(StandardCharsets.US_ASCII);

  private final String contentType;
  private final String extension;

  ImageType(String contentType, String extension) {
    this.contentType = contentType;
    this.extension = extension;
  }

  public String contentType() {
    return contentType;
  }

  /** S3 キーの拡張子（ドットなし）. */
  public String extension() {
    return extension;
  }

  /** ファイルの中身から形式を判定する. 対応外（pdf・svg など）なら空. */
  public static Optional<ImageType> detect(byte[] data) {
    if (startsWith(data, 0, JPEG_SIGNATURE)) {
      return Optional.of(JPEG);
    }
    if (startsWith(data, 0, PNG_SIGNATURE)) {
      return Optional.of(PNG);
    }
    if (startsWith(data, 0, GIF87A) || startsWith(data, 0, GIF89A)) {
      return Optional.of(GIF);
    }
    // WebP は "RIFF" + 4 バイトのサイズ + "WEBP"
    if (startsWith(data, 0, RIFF) && startsWith(data, 8, WEBP_MARK)) {
      return Optional.of(WEBP);
    }
    return Optional.empty();
  }

  private static boolean startsWith(byte[] data, int offset, byte[] signature) {
    if (data.length < offset + signature.length) {
      return false;
    }
    return Arrays.equals(data, offset, offset + signature.length, signature, 0, signature.length);
  }
}
