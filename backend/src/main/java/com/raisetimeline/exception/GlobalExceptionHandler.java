package com.raisetimeline.exception;

import com.raisetimeline.dto.ErrorResponse;
import com.raisetimeline.dto.ErrorResponse.FieldErrorItem;
import com.raisetimeline.logging.LogFields;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 例外をエラー応答の共通形式（機能要件 4 章）に変換する.
 *
 * <p>運用で追う必要がある例外だけログに出す（イベント名は docs/ログ設計.md 4 章）.
 * 入力エラーなど利用者の操作で普通に起きるものはアクセスログ（状態コード）だけで足りるので出さない.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  /** 入力検証エラー. 1 項目につきメッセージは 1 つ（未入力のエラーを優先）. */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException e) {
    Map<String, FieldError> byField = new LinkedHashMap<>();
    for (FieldError error : e.getBindingResult().getFieldErrors()) {
      byField.merge(error.getField(), error,
          (current, next) -> "NotBlank".equals(next.getCode()) ? next : current);
    }
    List<FieldErrorItem> fieldErrors = byField.values().stream()
        .map(error -> new FieldErrorItem(error.getField(), error.getDefaultMessage()))
        .toList();
    return ResponseEntity.badRequest()
        .body(new ErrorResponse("VALIDATION_ERROR", "入力内容を確認してください", fieldErrors));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ErrorResponse> handleNotReadable(HttpMessageNotReadableException e) {
    return ResponseEntity.badRequest()
        .body(ErrorResponse.of("VALIDATION_ERROR", "リクエストの形式が正しくありません"));
  }

  @ExceptionHandler(BadRequestException.class)
  public ResponseEntity<ErrorResponse> handleBadRequest(BadRequestException e) {
    return ResponseEntity.badRequest()
        .body(new ErrorResponse(e.getCode(), e.getMessage(), e.getFieldErrors()));
  }

  @ExceptionHandler(ConflictException.class)
  public ResponseEntity<ErrorResponse> handleConflict(ConflictException e) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(new ErrorResponse(e.getCode(), e.getMessage(), e.getFieldErrors()));
  }

  @ExceptionHandler(InvalidCredentialsException.class)
  public ResponseEntity<ErrorResponse> handleInvalidCredentials(InvalidCredentialsException e) {
    // 総当たりの検知に使う. 入力されたメールアドレスは個人情報なので出さない
    log.atInfo().addKeyValue(LogFields.EVENT, "auth.login_failed").log("Login failed");
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(ErrorResponse.of("INVALID_CREDENTIALS", e.getMessage()));
  }

  @ExceptionHandler(UnauthenticatedException.class)
  public ResponseEntity<ErrorResponse> handleUnauthenticated(UnauthenticatedException e) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(ErrorResponse.of("UNAUTHORIZED", e.getMessage()));
  }

  @ExceptionHandler(NotFoundException.class)
  public ResponseEntity<ErrorResponse> handleNotFound(NotFoundException e) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ErrorResponse.of("NOT_FOUND", e.getMessage()));
  }

  @ExceptionHandler(ForbiddenException.class)
  public ResponseEntity<ErrorResponse> handleForbidden(ForbiddenException e) {
    // 画面では他人の投稿・コメントの編集・削除メニューを出さないので、通常の操作では起きない
    log.atWarn().addKeyValue(LogFields.EVENT, "auth.forbidden").log("Forbidden operation");
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(ErrorResponse.of("FORBIDDEN", e.getMessage()));
  }

  /** パスの ID が数値でない（/api/posts/abc など）. 存在しないリソースとして扱う. */
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ErrorResponse.of("NOT_FOUND", "見つかりません"));
  }

  /** 画像アップロードのエラー（F12）. 状態コードは種類ごとに異なる（400・413・415・500）. */
  @ExceptionHandler(ImageException.class)
  public ResponseEntity<ErrorResponse> handleImage(ImageException e) {
    if (e.getCause() != null) {
      // S3 への保存・ファイルの読み込みの失敗（ImageService）
      log.atError().addKeyValue(LogFields.EVENT, "image.upload_failed").setCause(e)
          .log("Image upload failed");
    }
    return ResponseEntity.status(e.getStatus()).body(ErrorResponse.of(e.getCode(), e.getMessage()));
  }

  /** multipart の上限（spring.servlet.multipart.*）を超えた画像. */
  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException e) {
    return handleImage(ImageException.tooLarge());
  }

  /** 画像アップロード（multipart 限定）以外の更新系 API は JSON 限定. */
  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  public ResponseEntity<ErrorResponse> handleMediaType(HttpMediaTypeNotSupportedException e) {
    String message = e.getSupportedMediaTypes().contains(MediaType.MULTIPART_FORM_DATA)
        ? "multipart/form-data で送信してください"
        : "JSON で送信してください";
    return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
        .body(ErrorResponse.of("UNSUPPORTED_MEDIA_TYPE", message));
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<ErrorResponse> handleMethod(HttpRequestMethodNotSupportedException e) {
    return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
        .body(ErrorResponse.of("METHOD_NOT_ALLOWED", "このメソッドは使えません"));
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException e) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ErrorResponse.of("NOT_FOUND", "見つかりません"));
  }

  /** 想定外のエラー. 詳細はログにだけ出し、応答には含めない. */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
    log.atError().addKeyValue(LogFields.EVENT, "http.unhandled_error").setCause(e)
        .log("Unexpected error");
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(ErrorResponse.of("INTERNAL_ERROR", "サーバーでエラーが発生しました"));
  }
}
