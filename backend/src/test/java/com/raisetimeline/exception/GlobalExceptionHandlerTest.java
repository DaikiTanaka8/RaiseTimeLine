package com.raisetimeline.exception;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import com.raisetimeline.dto.ErrorResponse;
import com.raisetimeline.logging.LogCapture;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * GlobalExceptionHandler の単体テスト. 結合テストでは起こしにくい例外（想定外のエラー・multipart の上限超過など）の変換を確かめる.
 * よく起きる例外（400・401・403・404・409・415）の変換は各コントローラーの結合テストで確かめる.
 */
class GlobalExceptionHandlerTest {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

  @Test
  void 想定外のエラーは500で_内部の詳細を応答に含めない() {
    ResponseEntity<ErrorResponse> response;
    try (LogCapture logs = LogCapture.of(GlobalExceptionHandler.class)) {
      response = handler.handleUnexpected(
          new IllegalStateException("password=secret at db://internal"));

      var event = logs.events("http.unhandled_error").getFirst();
      assertThat(event.getLevel()).as("詳細はログにだけ出す").isEqualTo(Level.ERROR);
      assertThat(event.getThrowableProxy().getClassName())
          .isEqualTo(IllegalStateException.class.getName());
    }

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    assertThat(response.getBody()).isEqualTo(
        new ErrorResponse("INTERNAL_ERROR", "サーバーでエラーが発生しました", List.of()));
  }

  @Test
  void multipartの上限を超えた画像は413で_利用者の操作で起きるエラーなのでログに出さない() {
    ResponseEntity<ErrorResponse> response;
    try (LogCapture logs = LogCapture.of(GlobalExceptionHandler.class)) {
      response = handler.handleMaxUploadSize(new MaxUploadSizeExceededException(5 * 1024 * 1024));

      assertThat(logs.events()).isEmpty();
    }

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
    assertThat(response.getBody().code()).isEqualTo("IMAGE_TOO_LARGE");
    assertThat(response.getBody().message()).isEqualTo("画像は5MB以下にしてください");
  }

  @Test
  void S3への保存失敗は500で_原因の詳細は応答に含めない() {
    ResponseEntity<ErrorResponse> response;
    try (LogCapture logs = LogCapture.of(GlobalExceptionHandler.class)) {
      response =
          handler.handleImage(ImageException.uploadFailed(new RuntimeException("s3 internal")));

      assertThat(logs.events("image.upload_failed")).as("1 回だけ ERROR で記録する").hasSize(1);
    }

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    assertThat(response.getBody().code()).isEqualTo("IMAGE_UPLOAD_FAILED");
    assertThat(response.getBody().message()).doesNotContain("s3 internal");
  }

  @Test
  void ContentTypeの誤りはAPIに合わせてJSONかmultipartかを案内する() {
    ResponseEntity<ErrorResponse> json = handler.handleMediaType(
        new HttpMediaTypeNotSupportedException(MediaType.TEXT_PLAIN,
            List.of(MediaType.APPLICATION_JSON)));
    ResponseEntity<ErrorResponse> multipart = handler.handleMediaType(
        new HttpMediaTypeNotSupportedException(MediaType.APPLICATION_JSON,
            List.of(MediaType.MULTIPART_FORM_DATA)));

    assertThat(json.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    assertThat(json.getBody().message()).isEqualTo("JSON で送信してください");
    assertThat(multipart.getBody().message()).isEqualTo("multipart/form-data で送信してください");
  }
}
