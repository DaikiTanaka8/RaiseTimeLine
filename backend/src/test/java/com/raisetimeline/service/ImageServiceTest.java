package com.raisetimeline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.raisetimeline.dto.ImageUploadResponse;
import com.raisetimeline.exception.ImageException;
import com.raisetimeline.mapper.UploadMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkClientException;

/**
 * ImageService の単体テスト（F12）.
 *
 * <p>観点: 確認の順（ファイルなし → 用途 → サイズ → 形式）・5MB ちょうど／+1 バイトの境界・形式は中身で判定（拡張子・Content-Type は信用しない）・
 * キーは UUID・S3 の保存失敗は 500.
 */
@ExtendWith(MockitoExtension.class)
class ImageServiceTest {

  private static final long USER_ID = 7;
  private static final int FIVE_MB = 5 * 1024 * 1024;

  @Mock
  private UploadMapper uploadMapper;
  @Mock
  private ImageStorage imageStorage;
  @InjectMocks
  private ImageService imageService;

  @Test
  void 投稿用の画像はposts_年_月_UUIDのキーで記録して保存し_署名付きURLを返す() {
    when(imageStorage.presignedUrl(anyString())).thenReturn("https://signed");
    byte[] data = png(100);

    ImageUploadResponse response = imageService.upload(
        USER_ID, new MockMultipartFile("file", "photo.jpg", "image/jpeg", data), "post");

    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    assertThat(response.imageKey()).matches("posts/%04d/%02d/[0-9a-f-]{36}\\.png"
        .formatted(today.getYear(), today.getMonthValue()));
    assertThat(response.url()).isEqualTo("https://signed");
    verify(uploadMapper).insert(response.imageKey(), USER_ID, "post");
    verify(imageStorage).put(response.imageKey(), data, ImageType.PNG);
  }

  @Test
  void アイコン用の画像はavatars_ユーザーID_UUIDのキーになる() {
    ImageUploadResponse response = imageService.upload(USER_ID, file(png(10)), "avatar");

    assertThat(response.imageKey()).matches("avatars/7/[0-9a-f-]{36}\\.png");
    verify(uploadMapper).insert(response.imageKey(), USER_ID, "avatar");
  }

  @Test
  void 同じ画像でもアップロードするたびに違うキーになる() {
    String first = imageService.upload(USER_ID, file(png(10)), "post").imageKey();
    String second = imageService.upload(USER_ID, file(png(10)), "post").imageKey();

    assertThat(first).isNotEqualTo(second);
  }

  @ParameterizedTest
  @NullSource
  void ファイルがなければ400(MultipartFile file) {
    assertError(() -> imageService.upload(USER_ID, file, "post"),
        HttpStatus.BAD_REQUEST, "IMAGE_REQUIRED");
    verifyNoInteractions(uploadMapper, imageStorage);
  }

  @Test
  void 空のファイルは400() {
    assertError(() -> imageService.upload(USER_ID, file(new byte[0]), "post"),
        HttpStatus.BAD_REQUEST, "IMAGE_REQUIRED");
    verifyNoInteractions(uploadMapper, imageStorage);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "POST", "banner"})
  void 用途がpostとavatar以外なら400(String purpose) {
    assertError(() -> imageService.upload(USER_ID, file(png(10)), purpose),
        HttpStatus.BAD_REQUEST, "INVALID_IMAGE_PURPOSE");
    verifyNoInteractions(uploadMapper, imageStorage);
  }

  @Test
  void ちょうど5MBならアップロードできる() {
    imageService.upload(USER_ID, file(png(FIVE_MB)), "post");

    verify(imageStorage).put(anyString(), any(), eq(ImageType.PNG));
  }

  @Test
  void サイズが5MBを1バイトでも超えたら413で中身も読まない() {
    assertError(() -> imageService.upload(USER_ID, file(png(FIVE_MB + 1)), "post"),
        HttpStatus.CONTENT_TOO_LARGE, "IMAGE_TOO_LARGE");
    verifyNoInteractions(uploadMapper, imageStorage);
  }

  @Test
  void 拡張子とContentTypeが画像でも中身が画像でなければ415() {
    byte[] pdf = "%PDF-1.7 dummy".getBytes(StandardCharsets.US_ASCII);

    assertError(() -> imageService.upload(
            USER_ID, new MockMultipartFile("file", "a.png", "image/png", pdf), "post"),
        HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_IMAGE_TYPE");
    verifyNoInteractions(uploadMapper, imageStorage);
  }

  @Test
  void S3への保存に失敗したら500の例外を投げ_先に入れた記録はロールバックに任せる() {
    doThrow(SdkClientException.create("down")).when(imageStorage)
        .put(anyString(), any(), any());

    assertError(() -> imageService.upload(USER_ID, file(png(10)), "post"),
        HttpStatus.INTERNAL_SERVER_ERROR, "IMAGE_UPLOAD_FAILED");
    verify(uploadMapper).insert(anyString(), eq(USER_ID), eq("post"));
  }

  @Test
  void ファイルの読み込みに失敗したら500で記録しない() throws IOException {
    MultipartFile broken = mock(MultipartFile.class);
    when(broken.getSize()).thenReturn(10L);
    when(broken.getBytes()).thenThrow(new IOException("broken"));

    assertError(() -> imageService.upload(USER_ID, broken, "post"),
        HttpStatus.INTERNAL_SERVER_ERROR, "IMAGE_UPLOAD_FAILED");
    verifyNoInteractions(uploadMapper, imageStorage);
  }

  @Test
  void 保存した内容は受け取ったバイト列そのもの() {
    byte[] data = png(50);

    imageService.upload(USER_ID, file(data), "post");

    ArgumentCaptor<byte[]> captor = ArgumentCaptor.forClass(byte[].class);
    verify(imageStorage).put(anyString(), captor.capture(), eq(ImageType.PNG));
    assertThat(captor.getValue()).isEqualTo(data);
  }

  private static void assertError(ThrowingCallable call, HttpStatus status, String code) {
    ImageException e = catchThrowableOfType(ImageException.class, call);
    assertThat(e).isNotNull();
    assertThat(e.getStatus()).isEqualTo(status);
    assertThat(e.getCode()).isEqualTo(code);
  }

  private static MockMultipartFile file(byte[] data) {
    return new MockMultipartFile("file", "a.png", "image/png", data);
  }

  /** 先頭が PNG のマジックナンバーで、全体が size バイトのデータ. */
  private static byte[] png(int size) {
    byte[] data = new byte[size];
    Arrays.fill(data, (byte) 1);
    byte[] signature = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    System.arraycopy(signature, 0, data, 0, Math.min(size, signature.length));
    return data;
  }
}
