package com.raisetimeline.service;

import com.raisetimeline.entity.PostWithAuthor;
import com.raisetimeline.exception.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;

/**
 * 一覧上の位置（カーソル）. 投稿またはコメントの (created_at, id) の組.
 * タイムライン・プロフィールの投稿一覧（新しい順）とコメント一覧（古い順）で使う.
 * フォロー・フォロワー一覧では (フォロー日時, ユーザー id) の組として使う.
 *
 * <p>API では中身を意識させないよう Base64URL にした文字列（不透明な値）でやり取りする.
 *
 * @param createdAt 作成日時（UTC）
 * @param id 投稿 ID・コメント ID・ユーザー ID（同時刻の並びを決める）
 */
public record PostCursor(LocalDateTime createdAt, long id) {

  /** 受け付けるカーソル文字列の最大長（日時と ID を Base64 にしても十分収まる長さ）. */
  private static final int MAX_LENGTH = 100;

  /** 投稿の位置. */
  public static PostCursor of(PostWithAuthor post) {
    return new PostCursor(post.getCreatedAt(), post.getId());
  }

  /** API で返す文字列にする. */
  public String encode() {
    String raw = createdAt + "," + id;
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * API で受け取った文字列から戻す.
   *
   * @throws BadRequestException 形式が正しくない
   */
  public static PostCursor decode(String value) {
    if (value == null || value.isEmpty() || value.length() > MAX_LENGTH) {
      throw BadRequestException.invalidParameter();
    }
    try {
      String raw = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
      int comma = raw.indexOf(',');
      if (comma < 0) {
        throw BadRequestException.invalidParameter();
      }
      return new PostCursor(
          LocalDateTime.parse(raw.substring(0, comma)),
          Long.parseLong(raw.substring(comma + 1)));
    } catch (IllegalArgumentException | DateTimeParseException e) {
      // Base64 の不正・数値の不正（NumberFormatException は IllegalArgumentException の一種）
      throw BadRequestException.invalidParameter();
    }
  }
}
