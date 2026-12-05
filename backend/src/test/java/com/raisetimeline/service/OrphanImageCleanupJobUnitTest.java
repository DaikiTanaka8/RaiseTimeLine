package com.raisetimeline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.raisetimeline.logging.LogCapture;
import com.raisetimeline.logging.LogFields;
import com.raisetimeline.mapper.UploadMapper;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

/**
 * OrphanImageCleanupJob の単体テスト（F12）. 分岐（削除できた・使われていた・失敗した）を確かめる.
 * 実際の DB・S3 での動きは OrphanImageCleanupJobTest（結合テスト）で確かめる.
 */
@ExtendWith(MockitoExtension.class)
class OrphanImageCleanupJobUnitTest {

  @Mock
  private UploadMapper uploadMapper;
  @Mock
  private ImageStorage imageStorage;
  @InjectMocks
  private OrphanImageCleanupJob job;

  @Test
  void 二十四時間より前の孤児画像を最大1000件探す() {
    when(uploadMapper.findOrphanKeys(any(), eq(1000)))
        .thenReturn(List.of());

    try (LogCapture logs = LogCapture.of(OrphanImageCleanupJob.class)) {
      assertThat(job.cleanup()).isZero();

      assertThat(logs.events("job.orphan_image_cleanup"))
          .as("0 件でも実行したことを記録する（定期処理の監視用）").hasSize(1);
    }

    ArgumentCaptor<LocalDateTime> before = ArgumentCaptor.forClass(LocalDateTime.class);
    verify(uploadMapper).findOrphanKeys(before.capture(), eq(1000));
    assertThat(before.getValue())
        .isCloseTo(LocalDateTime.now(ZoneOffset.UTC).minusHours(24), within(1, ChronoUnit.MINUTES));
    verifyNoInteractions(imageStorage);
  }

  @Test
  void 記録を削除できた画像だけS3から消し_失敗しても残りを続ける() {
    when(uploadMapper.findOrphanKeys(any(), eq(1000)))
        .thenReturn(List.of("deleted", "now-used", "error", "deleted2"));
    when(uploadMapper.deleteIfOrphan("deleted")).thenReturn(1);
    when(uploadMapper.deleteIfOrphan("now-used")).thenReturn(0);
    when(uploadMapper.deleteIfOrphan("error"))
        .thenThrow(new DataAccessResourceFailureException("db down"));
    when(uploadMapper.deleteIfOrphan("deleted2")).thenReturn(1);

    try (LogCapture logs = LogCapture.of(OrphanImageCleanupJob.class)) {
      assertThat(job.cleanup()).isEqualTo(2);

      assertThat(LogCapture.keyValues(logs.events("image.orphan_cleanup_failed").getFirst()))
          .containsEntry(LogFields.IMAGE_KEY, "error");
      assertThat(LogCapture.keyValues(logs.events("job.orphan_image_cleanup").getFirst()))
          .as("監視で使う件数").containsEntry(LogFields.JOB_DELETED_COUNT, 2)
          .containsEntry(LogFields.JOB_FAILED_COUNT, 1);
    }

    verify(imageStorage).deleteQuietly("deleted");
    verify(imageStorage).deleteQuietly("deleted2");
    verify(imageStorage, never()).deleteQuietly("now-used");
    verify(imageStorage, never()).deleteQuietly("error");
    verify(imageStorage, times(2)).deleteQuietly(anyString());
  }
}
