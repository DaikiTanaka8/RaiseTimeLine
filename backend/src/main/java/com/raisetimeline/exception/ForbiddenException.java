package com.raisetimeline.exception;

/**
 * 他人のリソースを編集・削除しようとした（403. R07）.
 */
public class ForbiddenException extends RuntimeException {

  public ForbiddenException() {
    super("この操作は許可されていません");
  }
}
