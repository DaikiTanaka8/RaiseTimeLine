package com.raisetimeline.controller;

import com.raisetimeline.dto.ImageUploadResponse;
import com.raisetimeline.exception.ForbiddenException;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.service.ImageService;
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
   */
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
