package com.raisetimeline.dto;

/**
 * 投稿編集のリクエスト（F06）. 検証は PostService で行う（画像の有無で必須が決まるため）.
 *
 * <p>編集できるのは本文のみで、画像の追加・差し替えは受け付けない. 本文は投稿作成と同じく、
 * 改行を \n にそろえ、前後の空白を除く（R01）. 未指定は空文字として扱う.
 */
public record UpdatePostRequest(String body) {

  /** 入力の正規化. */
  public UpdatePostRequest {
    body = body == null ? "" : body.replaceAll("\\r\\n?", "\n").strip();
  }
}
