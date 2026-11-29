package com.raisetimeline.dto;

import java.util.List;

/**
 * コメント一覧の 1 ページ（20 件. 古い順）.
 *
 * @param nextCursor 続きを取得するときに渡す値. 末尾なら null
 */
public record CommentPageResponse(List<CommentResponse> items, String nextCursor) {
}
