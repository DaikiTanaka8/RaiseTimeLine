package com.raisetimeline.dto;

import java.util.List;

/**
 * 投稿作成のリクエスト（F05）. 検証は PostService で行う（本文と画像の組み合わせで必須が決まるため）.
 *
 * <p>本文は改行を \n にそろえ、前後の空白を除く（R01）. 未指定の本文は空文字、画像キーは空リストとして扱う.
 */
public record CreatePostRequest(String body, List<String> imageKeys) {

  /** 入力の正規化. */
  public CreatePostRequest {
    body = body == null ? "" : body.replaceAll("\\r\\n?", "\n").strip();
    imageKeys = imageKeys == null ? List.of() : List.copyOf(imageKeys);
  }
}
