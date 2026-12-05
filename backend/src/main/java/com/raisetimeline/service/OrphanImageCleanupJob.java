package com.raisetimeline.service;

import com.raisetimeline.logging.LogFields;
import com.raisetimeline.mapper.UploadMapper;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 孤児画像の掃除（F12）. アップロードしたが投稿にもアイコンにも使われなかった画像
 * （添付の取り消し、投稿・保存をやめた場合など）を S3 と uploads から削除する.
 */
@Component
public class OrphanImageCleanupJob {

  /** アップロードからこの時間が経っても使われていなければ削除する（投稿の入力途中の画像を消さないための猶予）. */
  static final Duration GRACE_PERIOD = Duration.ofHours(24);
  /** 1 回に削除する最大件数. 残りは翌日以降に削除する. */
  static final int BATCH_SIZE = 1000;

  private static final Logger log = LoggerFactory.getLogger(OrphanImageCleanupJob.class);

  private final UploadMapper uploadMapper;
  private final ImageStorage imageStorage;

  public OrphanImageCleanupJob(UploadMapper uploadMapper, ImageStorage imageStorage) {
    this.uploadMapper = uploadMapper;
    this.imageStorage = imageStorage;
  }

  /**
   * 毎日 UTC 4 時 30 分に実行する（期限切れリフレッシュトークンの削除の 30 分後）.
   *
   * <p>1 件ずつ「まだ使われていなければ」記録を削除し、削除できたものだけ S3 から消す. 判定の後に投稿・アイコンに
   * 使われた画像は、uploads への FK により記録を削除できないため、S3 からも消えない.
   * 何度実行しても結果は同じなので、サーバーが複数台で同時に動いても問題ない.
   *
   * @return 削除した件数
   */
  @Scheduled(cron = "0 30 4 * * *", zone = "UTC")
  public int cleanup() {
    LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC).minus(GRACE_PERIOD);
    List<String> keys = uploadMapper.findOrphanKeys(before, BATCH_SIZE);
    int deleted = 0;
    int failed = 0;
    for (String key : keys) {
      try {
        if (uploadMapper.deleteIfOrphan(key) == 1) {
          imageStorage.deleteQuietly(key);
          deleted++;
        }
      } catch (RuntimeException e) {
        failed++;
        log.atWarn().addKeyValue(LogFields.EVENT, "image.orphan_cleanup_failed")
            .addKeyValue(LogFields.IMAGE_KEY, key).setCause(e)
            .log("Failed to clean up orphan image: {}", key);
      }
    }
    // 0 件でも毎回出す（定期処理が動いていることを監視で確かめるため. docs/運用監視.md）
    log.atInfo().addKeyValue(LogFields.EVENT, "job.orphan_image_cleanup")
        .addKeyValue(LogFields.JOB_DELETED_COUNT, deleted)
        .addKeyValue(LogFields.JOB_FAILED_COUNT, failed)
        .log("Deleted {} orphan images ({} failed)", deleted, failed);
    return deleted;
  }
}
