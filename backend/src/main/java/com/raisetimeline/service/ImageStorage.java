package com.raisetimeline.service;

import com.raisetimeline.config.S3Properties;
import com.raisetimeline.logging.LogFields;
import java.util.Collection;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * 画像ファイルの保存先（S3）. バケットは非公開で、表示は有効期限付きの署名付き URL（F12）.
 */
@Service
public class ImageStorage {

  private static final Logger log = LoggerFactory.getLogger(ImageStorage.class);

  private final S3Client s3Client;
  private final S3Presigner s3Presigner;
  private final S3Properties properties;

  public ImageStorage(S3Client s3Client, S3Presigner s3Presigner, S3Properties properties) {
    this.s3Client = s3Client;
    this.s3Presigner = s3Presigner;
    this.properties = properties;
  }

  /**
   * 画像を保存する.
   *
   * @throws SdkException S3 への保存に失敗した
   */
  public void put(String key, byte[] data, ImageType type) {
    s3Client.putObject(
        request -> request.bucket(properties.bucket()).key(key).contentType(type.contentType()),
        RequestBody.fromBytes(data));
  }

  /**
   * 表示用の署名付き URL. 署名はローカルで計算するため S3 への通信は発生しない.
   *
   * @param key null（アイコン未設定など）なら null を返す
   */
  public String presignedUrl(String key) {
    if (key == null) {
      return null;
    }
    return s3Presigner.presignGetObject(presign -> presign
            .signatureDuration(properties.presignExpiration())
            .getObjectRequest(request -> request.bucket(properties.bucket()).key(key)))
        .url()
        .toString();
  }

  /**
   * 画像を削除する. 失敗してもエラーにせずログに残す（R15. 画像は S3 に残るがどこからも参照されない）.
   *
   * @return 削除できたか
   */
  public boolean deleteQuietly(String key) {
    try {
      s3Client.deleteObject(request -> request.bucket(properties.bucket()).key(key));
      return true;
    } catch (SdkException e) {
      log.atWarn().addKeyValue(LogFields.EVENT, "image.delete_failed")
          .addKeyValue(LogFields.IMAGE_KEY, key).setCause(e)
          .log("Failed to delete image from S3: {}", key);
      return false;
    }
  }

  /**
   * 実行中のトランザクションがコミットされてから画像を削除する. ロールバックされたら削除しない
   * （DB には残っているのにファイルだけ消える、を防ぐ）. トランザクション外ならすぐに削除する.
   */
  public void deleteAfterCommit(Collection<String> keys) {
    if (keys.isEmpty()) {
      return;
    }
    List<String> targets = List.copyOf(keys);
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      targets.forEach(this::deleteQuietly);
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
      @Override
      public void afterCommit() {
        targets.forEach(ImageStorage.this::deleteQuietly);
      }
    });
  }
}
