package com.raisetimeline;

import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * MyBatis の Mapper テストの共通設定. Mapper・DataSource・Flyway だけを起動し（Controller・Service・S3 は起動しない）、
 * SQL を本物の PostgreSQL（Testcontainers の使い捨てコンテナ）で実行して確かめる.
 *
 * <p>各テストはトランザクションの中で実行され、終わるとロールバックされる（テスト同士でデータが混ざらない）.
 * そのため PostgreSQL の CURRENT_TIMESTAMP（トランザクション開始時刻）はテスト中ずっと同じ値になる.
 * 日時の並びを確かめるときは、{@link TestDataHelper} で日時を指定して登録する.
 */
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresContainerConfiguration.class)
public abstract class MapperTestBase {

  /** テストデータの基準日時（UTC）. */
  protected static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 12, 0);

  @Autowired
  protected JdbcTemplate jdbcTemplate;

  protected TestDataHelper data;

  @BeforeEach
  void setUpTestData() {
    data = new TestDataHelper(jdbcTemplate);
  }
}
