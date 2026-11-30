package com.raisetimeline.exception;

import com.raisetimeline.dto.ErrorResponse.FieldErrorItem;
import java.util.List;

/**
 * 入力やパラメータが正しくない（400）. Bean Validation では表せない検証（複数項目の組み合わせなど）に使う.
 */
public class BadRequestException extends RuntimeException {

  private final String code;
  private final transient List<FieldErrorItem> fieldErrors;

  private BadRequestException(String code, String message, List<FieldErrorItem> fieldErrors) {
    super(message);
    this.code = code;
    this.fieldErrors = List.copyOf(fieldErrors);
  }

  /** 項目に紐づく入力エラー. */
  public static BadRequestException field(String field, String message) {
    return new BadRequestException(
        "VALIDATION_ERROR", "入力内容を確認してください", List.of(new FieldErrorItem(field, message)));
  }

  /** クエリパラメータ（tab・cursor など）が正しくない. */
  public static BadRequestException invalidParameter() {
    return new BadRequestException("INVALID_PARAMETER", "パラメータが正しくありません", List.of());
  }

  /** 自分自身をフォロー・フォロー解除しようとした（F13）. */
  public static BadRequestException selfFollow() {
    return new BadRequestException("SELF_FOLLOW", "自分自身はフォローできません", List.of());
  }

  public String getCode() {
    return code;
  }

  public List<FieldErrorItem> getFieldErrors() {
    return fieldErrors;
  }
}
