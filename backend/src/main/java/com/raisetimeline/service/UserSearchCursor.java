package com.raisetimeline.service;

import com.raisetimeline.entity.UserProfile;
import com.raisetimeline.exception.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;

/**
 * ユーザー検索（F15）の一覧上の位置（カーソル）. (一致の強さの順位, 登録日時, ユーザー id) の組.
 *
 * <p>API では中身を意識させないよう Base64URL にした文字列（不透明な値）でやり取りする.
 *
 * @param rank 一致の強さ. 0 = handle の完全一致（検索語が空なら全員 0）, 1 = handle の前方一致, 2 = その他
 * @param createdAt 登録日時（UTC）
 * @param id ユーザー ID（同時刻の並びを決める）
 */
public record UserSearchCursor(int rank, LocalDateTime createdAt, long id) {

  /** 受け付けるカーソル文字列の最大長（順位・日時・ID を Base64 にしても十分収まる長さ）. */
  private static final int MAX_LENGTH = 100;
  /** 順位の最大値（その他の一致）. */
  private static final int MAX_RANK = 2;

  /** 検索結果のユーザーの位置. */
  public static UserSearchCursor of(UserProfile user) {
    return new UserSearchCursor(user.getMatchRank(), user.getCreatedAt(), user.getId());
  }

  /** API で返す文字列にする. */
  public String encode() {
    String raw = rank + "," + createdAt + "," + id;
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * API で受け取った文字列から戻す.
   *
   * @throws BadRequestException 形式が正しくない
   */
  public static UserSearchCursor decode(String value) {
    if (value == null || value.isEmpty() || value.length() > MAX_LENGTH) {
      throw BadRequestException.invalidParameter();
    }
    try {
      String raw = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
      String[] parts = raw.split(",", -1);
      if (parts.length != 3) {
        throw BadRequestException.invalidParameter();
      }
      int rank = Integer.parseInt(parts[0]);
      if (rank < 0 || rank > MAX_RANK) {
        throw BadRequestException.invalidParameter();
      }
      return new UserSearchCursor(
          rank, LocalDateTime.parse(parts[1]), Long.parseLong(parts[2]));
    } catch (IllegalArgumentException | DateTimeParseException e) {
      // Base64 の不正・数値の不正（NumberFormatException は IllegalArgumentException の一種）
      throw BadRequestException.invalidParameter();
    }
  }
}
