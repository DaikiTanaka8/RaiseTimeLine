package com.raisetimeline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.raisetimeline.config.S3Properties;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * ImageStorage の単体テスト（F12・R15）. S3 はモックにし、「DB のコミット後に削除する」の分岐を確かめる.
 *
 * <p>実際の S3（S3Mock）への保存・削除は結合テスト（ImageControllerTest など）で確かめる.
 */
@ExtendWith(MockitoExtension.class)
class ImageStorageTest {

  @Mock
  private S3Client s3Client;
  @Mock
  private S3Presigner s3Presigner;
  @Mock
  private S3Properties properties;

  private ImageStorage storage;

  @BeforeEach
  void setUp() {
    storage = new ImageStorage(s3Client, s3Presigner, properties);
  }

  @AfterEach
  void clearSynchronization() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void キーがnullなら署名付きURLもnullでS3の設定も読まない() {
    assertThat(storage.presignedUrl(null)).isNull();
    verifyNoInteractions(s3Presigner);
  }

  @Test
  @SuppressWarnings("unchecked")
  void 削除に成功したらtrue_失敗したらログに残してfalse() {
    assertThat(storage.deleteQuietly("k1")).isTrue();

    when(s3Client.deleteObject(any(Consumer.class))).thenThrow(SdkClientException.create("down"));
    assertThat(storage.deleteQuietly("k2")).isFalse();
  }

  @Test
  void 削除するキーがなければ何もしない() {
    storage.deleteAfterCommit(List.of());

    verifyNoInteractions(s3Client);
  }

  @Test
  @SuppressWarnings("unchecked")
  void トランザクション外ならすぐに削除する() {
    storage.deleteAfterCommit(List.of("k1", "k2"));

    verify(s3Client, times(2)).deleteObject(any(Consumer.class));
  }

  @Test
  @SuppressWarnings("unchecked")
  void トランザクション中ならコミットされるまで削除しない() {
    TransactionSynchronizationManager.initSynchronization();

    storage.deleteAfterCommit(List.of("k1", "k2"));

    verify(s3Client, never()).deleteObject(any(Consumer.class));
    List<TransactionSynchronization> synchronizations =
        TransactionSynchronizationManager.getSynchronizations();
    assertThat(synchronizations).hasSize(1);

    synchronizations.getFirst().afterCommit();
    verify(s3Client, times(2)).deleteObject(any(Consumer.class));
  }

  @Test
  @SuppressWarnings("unchecked")
  void ロールバックされたら削除しない() {
    TransactionSynchronizationManager.initSynchronization();

    storage.deleteAfterCommit(List.of("k1"));
    TransactionSynchronizationManager.getSynchronizations().getFirst()
        .afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

    verify(s3Client, never()).deleteObject(any(Consumer.class));
  }

  @Test
  @SuppressWarnings("unchecked")
  void 一部の削除に失敗しても残りは削除する() {
    when(s3Client.deleteObject(any(Consumer.class)))
        .thenThrow(SdkClientException.create("down"))
        .thenReturn(null);

    storage.deleteAfterCommit(List.of("k1", "k2"));

    verify(s3Client, times(2)).deleteObject(any(Consumer.class));
  }
}
