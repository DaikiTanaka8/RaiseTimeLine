package com.raisetimeline.exception;

/**
 * リソースが存在しない、または削除済み（404）.
 */
public class NotFoundException extends RuntimeException {

  private NotFoundException(String message) {
    super(message);
  }

  public static NotFoundException post() {
    return new NotFoundException("投稿が見つかりません");
  }

  public static NotFoundException user() {
    return new NotFoundException("ユーザーが見つかりません");
  }

  public static NotFoundException comment() {
    return new NotFoundException("コメントは削除されています");
  }
}
