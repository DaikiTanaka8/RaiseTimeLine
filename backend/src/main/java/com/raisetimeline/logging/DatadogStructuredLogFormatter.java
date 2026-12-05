package com.raisetimeline.logging;

import ch.qos.logback.classic.pattern.ThrowableProxyConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxy;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.json.JsonWriter.Members;
import org.springframework.boot.logging.StackTracePrinter;
import org.springframework.boot.logging.structured.ContextPairs;
import org.springframework.boot.logging.structured.JsonWriterStructuredLogFormatter;
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer;
import org.springframework.core.env.Environment;

/**
 * ログを Datadog の標準属性に合わせた JSON（1 行 1 イベント）で出力する（docs/ログ設計.md 3 章）.
 *
 * <p>{@code logging.structured.format.console} / {@code logging.structured.format.file} にこのクラス名を
 * 指定すると Spring Boot が使う. Datadog Agent がこの JSON をそのまま取り込めるよう、
 * レベルは {@code status}、ロガー名は {@code logger.name}、例外は {@code error.*} に出す.
 * MDC とキー・値（SLF4J の {@code addKeyValue}）は名前の「.」で階層にする
 * （Datadog の APM を入れると MDC に入る {@code dd.trace_id} も {@code dd.trace_id} として出る）.
 */
public class DatadogStructuredLogFormatter extends JsonWriterStructuredLogFormatter<ILoggingEvent> {

  /** サービス名（Datadog の service）. 環境変数 DD_SERVICE. */
  static final String SERVICE_PROPERTY = "app.logging.service";
  /** 環境名（Datadog の env）. 環境変数 DD_ENV. */
  static final String ENV_PROPERTY = "app.logging.env";
  /** バージョン（Datadog の version）. 環境変数 DD_VERSION. */
  static final String VERSION_PROPERTY = "app.logging.version";

  /** Spring Boot が引数を渡して生成する. */
  public DatadogStructuredLogFormatter(
      Environment environment,
      @Nullable StackTracePrinter stackTracePrinter,
      ContextPairs contextPairs,
      ThrowableProxyConverter throwableProxyConverter,
      StructuredLoggingJsonMembersCustomizer.Builder<?> customizerBuilder) {
    super(members -> jsonMembers(
            environment, stackTracePrinter, contextPairs, throwableProxyConverter, members),
        customizerBuilder.nested().build());
  }

  private static void jsonMembers(
      Environment environment,
      @Nullable StackTracePrinter stackTracePrinter,
      ContextPairs contextPairs,
      ThrowableProxyConverter throwableProxyConverter,
      Members<ILoggingEvent> members) {
    members.add("timestamp", ILoggingEvent::getInstant).as(DatadogStructuredLogFormatter::timestamp);
    members.add("status", ILoggingEvent::getLevel).as(Object::toString);
    members.add("message", ILoggingEvent::getFormattedMessage);
    members.add("service", environment.getProperty(SERVICE_PROPERTY,
        environment.getProperty("spring.application.name", ""))).whenHasLength();
    members.add("env", environment.getProperty(ENV_PROPERTY, "")).whenHasLength();
    members.add("version", environment.getProperty(VERSION_PROPERTY, "")).whenHasLength();
    members.add("logger").usingMembers(logger -> {
      logger.add("name", ILoggingEvent::getLoggerName);
      logger.add("thread_name", ILoggingEvent::getThreadName);
    });
    members.add().usingPairs(contextPairs.nested(pairs -> {
      pairs.addMapEntries(ILoggingEvent::getMDCPropertyMap);
      pairs.add(ILoggingEvent::getKeyValuePairs, pair -> pair.key, pair -> pair.value);
    }));
    members.add("error").whenNotNull(ILoggingEvent::getThrowableProxy).usingMembers(error -> {
      error.add("kind", ILoggingEvent::getThrowableProxy).as(IThrowableProxy::getClassName);
      error.add("message", ILoggingEvent::getThrowableProxy).as(IThrowableProxy::getMessage)
          .whenNotNull();
      error.add("stack", event -> stackTrace(event, stackTracePrinter, throwableProxyConverter));
    });
  }

  /** ISO 8601（UTC・ミリ秒まで）. Datadog が日時として自動で認識する形式. */
  private static String timestamp(Instant instant) {
    return instant.truncatedTo(ChronoUnit.MILLIS).toString();
  }

  /** logging.structured.json.stacktrace.* の設定があればそれに従い、なければ Logback の標準の形で出す. */
  private static String stackTrace(
      ILoggingEvent event,
      @Nullable StackTracePrinter stackTracePrinter,
      ThrowableProxyConverter throwableProxyConverter) {
    if (stackTracePrinter != null && event.getThrowableProxy() instanceof ThrowableProxy proxy) {
      return stackTracePrinter.printStackTraceToString(proxy.getThrowable());
    }
    return throwableProxyConverter.convert(event);
  }
}
