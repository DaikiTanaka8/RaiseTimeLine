package com.raisetimeline;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * テスト用のコンテナ. PostgreSQL（本番と同じ PostgreSQL で Flyway・制約を確認する）と
 * S3Mock（S3 互換サーバー. 画像の保存・削除を本物の AWS SDK で確認する）.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

  /** テスト用の画像バケット. */
  public static final String BUCKET = "raisetimeline-test";

  private static final int S3MOCK_PORT = 9090;

  @Bean
  @ServiceConnection
  PostgreSQLContainer postgresContainer() {
    return new PostgreSQLContainer(DockerImageName.parse("postgres:17"));
  }

  @Bean
  GenericContainer<?> s3MockContainer() {
    return new GenericContainer<>(DockerImageName.parse("adobe/s3mock:5.2.3"))
        .withEnv("COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS", BUCKET)
        .withEnv("COM_ADOBE_TESTING_S3MOCK_STORE_REGION", "ap-northeast-1")
        .withExposedPorts(S3MOCK_PORT)
        .waitingFor(Wait.forHttp("/").forPort(S3MOCK_PORT).forStatusCode(200));
  }

  @Bean
  DynamicPropertyRegistrar s3Properties(GenericContainer<?> s3MockContainer) {
    return registry -> {
      registry.add("app.s3.endpoint", () -> "http://" + s3MockContainer.getHost() + ":"
          + s3MockContainer.getMappedPort(S3MOCK_PORT));
      registry.add("app.s3.bucket", () -> BUCKET);
      registry.add("app.s3.region", () -> "ap-northeast-1");
    };
  }
}
