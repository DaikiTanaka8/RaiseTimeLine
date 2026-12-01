package com.raisetimeline.config;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * API 仕様書（OpenAPI）に載せるエラー応答. 応答の形は共通形式（ErrorResponse）で、状態コードと説明だけを書く.
 *
 * <p>例外ハンドラー（GlobalExceptionHandler）は ResponseEntity を返すため、どの API がどのエラーを返すかを
 * springdoc は自動では判断できない. そのため API ごとにこの注釈で明示する.
 * 401（未ログイン）と 400（リクエストボディの不正）は {@link OpenApiConfig} がまとめて付ける.
 *
 * <pre>
 * &#64;ApiErrorResponse(status = 404, description = "投稿が存在しない")
 * </pre>
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(ApiErrorResponse.List.class)
public @interface ApiErrorResponse {

  /** HTTP ステータスコード. */
  int status();

  /** どんなときに返すか. */
  String description();

  /** 複数指定するための入れ物（直接は使わない）. */
  @Documented
  @Target(ElementType.METHOD)
  @Retention(RetentionPolicy.RUNTIME)
  @interface List {

    /** 指定したエラー応答. */
    ApiErrorResponse[] value();
  }
}
