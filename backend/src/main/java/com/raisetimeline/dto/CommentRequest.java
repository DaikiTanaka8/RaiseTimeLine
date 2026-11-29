package com.raisetimeline.dto;

/**
 * コメント投稿・編集のリクエスト（F09・F10）. 検証は CommentService で行う.
 *
 * <p>本文は改行を \n にそろえ、前後の空白を除く（投稿と同じ）. 未指定は空文字として扱う.
 * コメントした人はログイン情報から決めるため、userId などの項目は受け取らない.
 */
public record CommentRequest(String body) {

  /** 入力の正規化. */
  public CommentRequest {
    body = body == null ? "" : body.replaceAll("\\r\\n?", "\n").strip();
  }
}
