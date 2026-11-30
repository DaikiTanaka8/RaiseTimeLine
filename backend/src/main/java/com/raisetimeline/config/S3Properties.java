package com.raisetimeline.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 画像の保存先（S3）の設定（application.properties の app.s3.*）.
 *
 * @param bucket 画像バケット名. .env または環境変数 S3_BUCKET で渡す
 * @param region リージョン
 * @param endpoint S3 互換サーバーの URL（ローカルの S3Mock）. 空なら AWS の S3 に接続する
 * @param presignExpiration 署名付き URL の有効期間
 */
@ConfigurationProperties("app.s3")
public record S3Properties(
    String bucket,
    String region,
    String endpoint,
    Duration presignExpiration) {

  /** S3 互換サーバーに接続するか. */
  public boolean hasEndpoint() {
    return endpoint != null && !endpoint.isBlank();
  }
}
