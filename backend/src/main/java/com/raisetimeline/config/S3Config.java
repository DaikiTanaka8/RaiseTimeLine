package com.raisetimeline.config;

import java.net.URI;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * S3 のクライアント（F12）.
 *
 * <p>本番（endpoint が空）は既定の認証情報（EC2 の IAM ロール）で AWS の S3 に接続する. アクセスキーはコードにも設定にも置かない.
 * ローカル開発・テスト（endpoint あり）は S3 互換サーバー（S3Mock）に接続する. S3Mock は署名を検証しないので認証情報はダミーでよい.
 */
@Configuration(proxyBeanMethods = false)
public class S3Config {

  @Bean(destroyMethod = "close")
  S3Client s3Client(S3Properties properties) {
    var builder = S3Client.builder()
        .region(Region.of(properties.region()))
        .credentialsProvider(credentials(properties));
    if (properties.hasEndpoint()) {
      builder.endpointOverride(URI.create(properties.endpoint())).forcePathStyle(true);
    }
    return builder.build();
  }

  @Bean(destroyMethod = "close")
  S3Presigner s3Presigner(S3Properties properties) {
    var builder = S3Presigner.builder()
        .region(Region.of(properties.region()))
        .credentialsProvider(credentials(properties));
    if (properties.hasEndpoint()) {
      builder.endpointOverride(URI.create(properties.endpoint()))
          .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
    }
    return builder.build();
  }

  private static AwsCredentialsProvider credentials(S3Properties properties) {
    if (properties.hasEndpoint()) {
      return StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local"));
    }
    return DefaultCredentialsProvider.builder().build();
  }
}
