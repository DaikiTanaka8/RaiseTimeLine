package com.raisetimeline.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.pattern.ThrowableProxyConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggingEvent;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.KeyValuePair;
import org.springframework.boot.logging.structured.StructuredLogFormatter;
import org.springframework.boot.logging.structured.StructuredLogFormatterFactory;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * DatadogStructuredLogFormatter の単体テスト（docs/ログ設計.md 3 章の項目どおりの JSON になるか）.
 *
 * <p>本番と同じく Spring Boot の StructuredLogFormatterFactory からクラス名で生成する.
 */
class DatadogStructuredLogFormatterTest {

  private static final Instant TIME = Instant.parse("2026-12-05T03:04:05.678912Z");

  private final LoggerContext loggerContext = new LoggerContext();
  private final ThrowableProxyConverter throwableProxyConverter = new ThrowableProxyConverter();
  private final JsonMapper jsonMapper = JsonMapper.builder().build();
  private MockEnvironment environment;

  @BeforeEach
  void setUp() {
    throwableProxyConverter.setContext(loggerContext);
    throwableProxyConverter.start();
    environment = new MockEnvironment()
        .withProperty("spring.application.name", "raise-timeline")
        .withProperty(DatadogStructuredLogFormatter.ENV_PROPERTY, "prod")
        .withProperty(DatadogStructuredLogFormatter.VERSION_PROPERTY, "abc1234");
  }

  @Test
  void Datadogの標準属性の名前で1行のJSONを出す() {
    String line = formatter().format(event(Level.WARN, "Login failed", null));

    assertThat(line).endsWith("\n");
    assertThat(line.strip()).doesNotContain("\n");
    JsonNode json = parse(line);
    assertThat(json.get("timestamp").asString()).as("UTC・ミリ秒まで").isEqualTo("2026-12-05T03:04:05.678Z");
    assertThat(json.get("status").asString()).isEqualTo("WARN");
    assertThat(json.get("message").asString()).isEqualTo("Login failed");
    assertThat(json.get("service").asString()).isEqualTo("raise-timeline");
    assertThat(json.get("env").asString()).isEqualTo("prod");
    assertThat(json.get("version").asString()).isEqualTo("abc1234");
    assertThat(json.at("/logger/name").asString()).isEqualTo("com.raisetimeline.Sample");
    assertThat(json.at("/logger/thread_name").asString()).isEqualTo("main");
    assertThat(json.has("error")).as("例外がなければ error は出さない").isFalse();
  }

  @Test
  void service_envの設定があればそれを使い_versionが空なら項目を出さない() {
    environment.setProperty(DatadogStructuredLogFormatter.SERVICE_PROPERTY, "rtl-api");
    environment.setProperty(DatadogStructuredLogFormatter.VERSION_PROPERTY, "");

    JsonNode json = parse(formatter().format(event(Level.INFO, "hello", null)));

    assertThat(json.get("service").asString()).isEqualTo("rtl-api");
    assertThat(json.has("version")).isFalse();
  }

  @Test
  void service_env_versionがどれもなければ項目を出さない() {
    environment = new MockEnvironment();

    JsonNode json = parse(formatter().format(event(Level.INFO, "hello", null)));

    assertThat(json.has("service")).isFalse();
    assertThat(json.has("env")).isFalse();
    assertThat(json.has("version")).isFalse();
  }

  @Test
  void MDCとキー値は名前のドットで階層にする() {
    LoggingEvent event = event(Level.INFO, "GET /api/posts/{id} 200 3ms", null, Map.of(
        LogFields.REQUEST_ID, "req-1",
        LogFields.USER_ID, "42",
        "dd.trace_id", "123456789"));
    event.addKeyValuePair(new KeyValuePair(LogFields.EVENT, "http.request"));
    event.addKeyValuePair(new KeyValuePair(LogFields.HTTP_METHOD, "GET"));
    event.addKeyValuePair(new KeyValuePair(LogFields.HTTP_STATUS, 200));
    event.addKeyValuePair(new KeyValuePair(LogFields.DURATION, 3_000_000L));

    JsonNode json = parse(formatter().format(event));

    assertThat(json.at("/http/request_id").asString()).isEqualTo("req-1");
    assertThat(json.at("/http/method").asString()).isEqualTo("GET");
    assertThat(json.at("/http/status_code").asInt()).as("数値のまま出す").isEqualTo(200);
    assertThat(json.at("/usr/id").asString()).isEqualTo("42");
    assertThat(json.at("/evt/name").asString()).isEqualTo("http.request");
    assertThat(json.at("/dd/trace_id").asString()).as("APM とログを結び付ける ID").isEqualTo("123456789");
    assertThat(json.get("duration").asLong()).isEqualTo(3_000_000L);
  }

  @Test
  void 例外はerrorの種類_メッセージ_スタックトレースに出す() {
    JsonNode json = parse(formatter().format(
        event(Level.ERROR, "Unexpected error", new IllegalStateException("boom"))));

    assertThat(json.at("/error/kind").asString()).isEqualTo("java.lang.IllegalStateException");
    assertThat(json.at("/error/message").asString()).isEqualTo("boom");
    assertThat(json.at("/error/stack").asString())
        .contains("java.lang.IllegalStateException: boom")
        .contains("at ");
  }

  @Test
  void メッセージのない例外はerrorのmessageを出さない() {
    JsonNode json = parse(formatter().format(
        event(Level.ERROR, "Unexpected error", new IllegalStateException())));

    assertThat(json.at("/error/kind").asString()).isEqualTo("java.lang.IllegalStateException");
    assertThat(json.at("/error").has("message")).isFalse();
  }

  @Test
  void スタックトレースの設定があればそれに従う() {
    environment.setProperty("logging.structured.json.stacktrace.root", "first");
    environment.setProperty("logging.structured.json.stacktrace.max-length", "40");

    JsonNode json = parse(formatter().format(
        event(Level.ERROR, "Unexpected error", new IllegalStateException("boom"))));

    assertThat(json.at("/error/stack").asString()).hasSizeLessThanOrEqualTo(40);
  }

  private StructuredLogFormatter<ILoggingEvent> formatter() {
    return new StructuredLogFormatterFactory<>(ILoggingEvent.class, environment,
        parameters -> parameters.add(ThrowableProxyConverter.class, throwableProxyConverter),
        formatters -> { })
        .get(DatadogStructuredLogFormatter.class.getName());
  }

  private LoggingEvent event(Level level, String message, Throwable throwable) {
    return event(level, message, throwable, Map.of());
  }

  private LoggingEvent event(
      Level level, String message, Throwable throwable, Map<String, String> mdc) {
    LoggingEvent event = new LoggingEvent(
        "fqcn", loggerContext.getLogger("com.raisetimeline.Sample"), level, message, throwable, null);
    event.setInstant(TIME);
    event.setThreadName("main");
    event.setMDCPropertyMap(mdc);
    return event;
  }

  private JsonNode parse(String line) {
    return jsonMapper.readTree(line);
  }
}
