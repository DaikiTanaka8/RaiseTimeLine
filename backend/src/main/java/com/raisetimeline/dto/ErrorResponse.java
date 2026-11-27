package com.raisetimeline.dto;

import java.util.List;

/**
 * エラー応答の共通形式（機能要件 4 章）.
 */
public record ErrorResponse(String code, String message, List<FieldErrorItem> fieldErrors) {

  /** 項目ごとのエラー. */
  public record FieldErrorItem(String field, String message) {
  }

  public static ErrorResponse of(String code, String message) {
    return new ErrorResponse(code, message, List.of());
  }
}
