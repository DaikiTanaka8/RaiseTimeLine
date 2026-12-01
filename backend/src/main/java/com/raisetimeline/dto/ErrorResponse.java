package com.raisetimeline.dto;

import java.util.List;

/**
 * エラー応答の共通形式（機能要件 4 章）.
 *
 * @param code エラーの種類（VALIDATION_ERROR・UNAUTHORIZED・FORBIDDEN・NOT_FOUND など）
 * @param message 画面に表示できるメッセージ
 * @param fieldErrors 項目ごとのエラー. 項目に関係しないエラーでは空
 */
public record ErrorResponse(String code, String message, List<FieldErrorItem> fieldErrors) {

  /**
   * 項目ごとのエラー.
   *
   * @param field リクエストの項目名（body・email など）
   * @param message その項目のメッセージ
   */
  public record FieldErrorItem(String field, String message) {
  }

  public static ErrorResponse of(String code, String message) {
    return new ErrorResponse(code, message, List.of());
  }
}
