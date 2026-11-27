package com.raisetimeline.exception;

/**
 * ログイン失敗（401）. メール未登録とパスワード違いを区別しない.
 */
public class InvalidCredentialsException extends RuntimeException {

  public InvalidCredentialsException() {
    super("メールアドレスまたはパスワードが違います");
  }
}
