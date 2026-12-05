package com.raisetimeline.dto;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 文字列の長さが max 文字以内か. 絵文字などのサロゲートペアも 1 文字として数える（コードポイント数）.
 *
 * <p>{@code @Size} は UTF-16 の長さ（{@code String.length()}）で数えるため、絵文字を 2 文字と数えてしまう.
 * 画面の文字数カウンタ・プロフィール編集（UserService）・DB の VARCHAR と数え方をそろえるために使う.
 * null は有効とする（必須かどうかは {@code @NotBlank} で確かめる）.
 */
@Documented
@Constraint(validatedBy = MaxCodePoints.Validator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface MaxCodePoints {

  /** 最大文字数. */
  int value();

  /** エラーメッセージ. */
  String message();

  /** 検証のグループ. */
  Class<?>[] groups() default {};

  /** 追加情報. */
  Class<? extends Payload>[] payload() default {};

  /** {@link MaxCodePoints} の検証. */
  class Validator implements ConstraintValidator<MaxCodePoints, String> {

    private int max;

    @Override
    public void initialize(MaxCodePoints annotation) {
      this.max = annotation.value();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
      return value == null || value.codePointCount(0, value.length()) <= max;
    }
  }
}
