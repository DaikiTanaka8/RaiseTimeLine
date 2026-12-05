package com.raisetimeline.logging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.slf4j.LoggerFactory;
import org.slf4j.event.KeyValuePair;

/**
 * テスト中に出たログを受け取る. try-with-resources で使い、終わったら外す.
 *
 * <pre>{@code
 * try (LogCapture logs = LogCapture.of(RequestLoggingFilter.class)) {
 *   ...
 *   assertThat(logs.events()).hasSize(1);
 * }
 * }</pre>
 */
public final class LogCapture implements AutoCloseable {

  private final Logger logger;
  private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

  private LogCapture(Class<?> type) {
    this.logger = (Logger) LoggerFactory.getLogger(type);
    appender.start();
    logger.addAppender(appender);
  }

  public static LogCapture of(Class<?> type) {
    return new LogCapture(type);
  }

  public List<ILoggingEvent> events() {
    return List.copyOf(appender.list);
  }

  /** イベント名（evt.name）が一致するログ. */
  public List<ILoggingEvent> events(String eventName) {
    return events().stream()
        .filter(event -> eventName.equals(keyValues(event).get(LogFields.EVENT)))
        .toList();
  }

  /** ログのキー・値（addKeyValue で付けたもの）. */
  public static Map<String, Object> keyValues(ILoggingEvent event) {
    List<KeyValuePair> pairs = Objects.requireNonNullElse(event.getKeyValuePairs(), List.of());
    return pairs.stream().collect(Collectors.toMap(pair -> pair.key, pair -> pair.value));
  }

  @Override
  public void close() {
    logger.detachAppender(appender);
    appender.stop();
  }
}
