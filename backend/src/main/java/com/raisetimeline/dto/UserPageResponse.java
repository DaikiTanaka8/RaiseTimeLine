package com.raisetimeline.dto;

import java.util.List;

/**
 * フォロー中・フォロワー一覧の 1 ページ（20 件. フォロー日時の新しい順）.
 *
 * @param nextCursor 続きを取得するときに渡す値. 末尾なら null
 */
public record UserPageResponse(List<UserResponse> items, String nextCursor) {
}
