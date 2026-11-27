package com.raisetimeline.exception;

/**
 * トークンは有効だがユーザーが存在しないなど、ログイン状態として扱えない（401）.
 */
public class UnauthenticatedException extends RuntimeException {

  public UnauthenticatedException() {
    super("ログインしてください");
  }
}
