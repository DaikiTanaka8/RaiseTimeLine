package com.raisetimeline;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * テスト用の PostgreSQL コンテナ（本番と同じ PostgreSQL 17）. テストの間だけ起動する使い捨ての DB で、
 * 開発用（docker compose のポート 5433）・本番の DB には接続しない.
 *
 * <p>H2 などの組み込み DB は使わない. 本体の SQL が PostgreSQL 固有の構文（DELETE ... RETURNING・
 * ON CONFLICT・ILIKE ... ESCAPE・正規表現の CHECK 制約・式インデックス）を使っており、同じ SQL を確かめられないため.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresContainerConfiguration {

  @Bean
  @ServiceConnection
  PostgreSQLContainer postgresContainer() {
    return new PostgreSQLContainer(DockerImageName.parse("postgres:17"));
  }
}
