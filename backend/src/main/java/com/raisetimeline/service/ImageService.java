package com.raisetimeline.service;

import com.raisetimeline.dto.ImageUploadResponse;
import com.raisetimeline.exception.ImageException;
import com.raisetimeline.mapper.UploadMapper;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkException;

/**
 * 画像アップロード（F12）. 中身で形式を判定し、ファイル名は UUID に置き換えて S3 に保存する.
 * 誰がどの用途でアップロードしたかを uploads に記録し、投稿・アイコンへの紐づけ時に本人の画像かを確認する.
 */
@Service
public class ImageService {

  /** 1 枚の最大サイズ（5MB）. */
  static final long MAX_SIZE = 5L * 1024 * 1024;

  private static final Logger log = LoggerFactory.getLogger(ImageService.class);

  private final UploadMapper uploadMapper;
  private final ImageStorage imageStorage;

  public ImageService(UploadMapper uploadMapper, ImageStorage imageStorage) {
    this.uploadMapper = uploadMapper;
    this.imageStorage = imageStorage;
  }

  /**
   * 画像を 1 枚アップロードする. 元のファイル名・Content-Type は使わない.
   *
   * <p>uploads の記録を先に INSERT し、S3 への保存に失敗したらロールバックする（記録だけ残らないように）.
   *
   * @param purpose post / avatar
   * @throws ImageException ファイルなし・用途が不正・5MB 超・対応外の形式・S3 への保存に失敗
   */
  @Transactional
  public ImageUploadResponse upload(long userId, MultipartFile file, String purpose) {
    if (file == null || file.isEmpty()) {
      throw ImageException.required();
    }
    ImagePurpose imagePurpose = ImagePurpose.parse(purpose);
    if (file.getSize() > MAX_SIZE) {
      throw ImageException.tooLarge();
    }
    byte[] data = readBytes(file);
    ImageType type = ImageType.detect(data).orElseThrow(ImageException::unsupportedType);

    String key = newKey(userId, imagePurpose, type);
    uploadMapper.insert(key, userId, imagePurpose.value());
    try {
      imageStorage.put(key, data, type);
    } catch (SdkException e) {
      log.error("Failed to upload image to S3: {}", key, e);
      throw ImageException.uploadFailed(e);
    }
    return new ImageUploadResponse(key, imageStorage.presignedUrl(key));
  }

  /** 投稿画像は posts/{yyyy}/{mm}/{uuid}.{ext}、アイコンは avatars/{userId}/{uuid}.{ext}（UTC）. */
  private String newKey(long userId, ImagePurpose purpose, ImageType type) {
    String name = UUID.randomUUID() + "." + type.extension();
    return switch (purpose) {
      case POST -> {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        yield "posts/%04d/%02d/%s".formatted(today.getYear(), today.getMonthValue(), name);
      }
      case AVATAR -> "avatars/" + userId + "/" + name;
    };
  }

  private static byte[] readBytes(MultipartFile file) {
    try {
      return file.getBytes();
    } catch (IOException e) {
      throw ImageException.uploadFailed(e);
    }
  }
}
