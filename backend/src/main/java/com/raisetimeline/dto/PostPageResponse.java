package com.raisetimeline.dto;

import java.util.List;

/**
 * タイムラインの 1 ページ（20 件）.
 *
 * @param nextCursor 次のページを取得するときに渡す値. 末尾なら null
 * @param newestCursor 先頭ページ（cursor 未指定）の先頭投稿の位置. 新着件数の確認（since）に使う.
 *     2 ページ目以降と 0 件のときは null
 */
public record PostPageResponse(List<PostResponse> items, String nextCursor, String newestCursor) {
}
