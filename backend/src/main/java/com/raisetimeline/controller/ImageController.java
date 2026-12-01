package com.raisetimeline.controller;

import com.raisetimeline.config.ApiErrorResponse;
import com.raisetimeline.config.OpenApiConfig;
import com.raisetimeline.dto.ImageUploadResponse;
import com.raisetimeline.exception.ForbiddenException;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.service.ImageService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 画像アップロード API（F12）. アップロードした画像は、投稿作成・プロフィール更新でキーを指定して紐づける.
 */
@RestController
@RequestMapping("/api/images")
@Tag(name = OpenApiConfig.TAG_IMAGE)
public class ImageController {

  /** CSRF 対策で必須にするヘッダー. */
  static final String REQUESTED_WITH = "XMLHttpRequest";

  private final ImageService imageService;

  public ImageController(ImageService imageService) {
    this.imageService = imageService;
  }

  /**
   * 画像を 1 枚アップロードする.
   *
   * <p>他の更新系 API は JSON 限定にすることで CSRF を防いでいる（SameSite=Lax の Cookie と合わせて）.
   * multipart/form-data は他サイトの HTML フォームからも送れるため、フォームでは付けられない
   * X-Requested-With ヘッダーを必須にする（付けると CORS のプリフライトが必要になり、他サイトからは送れない）.
   *
   * @param requestedWith 必須. XMLHttpRequest を指定する（CSRF 対策）
   * @param file 画像ファイル（jpeg・png・gif・webp. 5MB 以下. 拡張子ではなく中身で判定する）
   * @param purpose 用途. post（投稿の添付）または avatar（アイコン）. multipart の項目として送る（クエリでもよい）
   */
  @ApiErrorResponse(status = 400, description = "ファイルがない・purpose が正しくない")
  @ApiErrorResponse(status = 403, description = "X-Requested-With: XMLHttpRequest がない")
  @ApiErrorResponse(status = 413, description = "5MB を超えている")
  @ApiErrorResponse(status = 415, description = "対応していない形式（jpeg・png・gif・webp 以外）")
  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ImageUploadResponse upload(
      @AuthenticationPrincipal AuthUser authUser,
      @RequestHeader(name = "X-Requested-With", required = false) String requestedWith,
      @RequestPart(name = "file", required = false) MultipartFile file,
      @RequestParam(name = "purpose", required = false) String purpose) {
    if (!REQUESTED_WITH.equals(requestedWith)) {
      throw new ForbiddenException();
    }
    return imageService.upload(authUser.id(), file, purpose);
  }
}
