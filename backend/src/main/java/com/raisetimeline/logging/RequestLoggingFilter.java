package com.raisetimeline.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

/**
 * リクエスト ID の発行とアクセスログ（docs/ログ設計.md 4 章 http.request）.
 *
 * <p>Spring Security より前（一番外側）で動き、リクエストごとに次のことを行う.
 * <ul>
 *   <li>リクエスト ID を発行して MDC に入れ（その間に出たログすべてに付く）、応答ヘッダー X-Request-Id で返す
 *   <li>終わったらアクセスログを 1 行出す（メソッド・ルート・状態コード・処理時間・ユーザー ID）
 * </ul>
 *
 * <p>差別化ポイント（閲覧数を扱わない. ログ集計も行わない）を守るため、URL は実際のパスではなく
 * ルートのひな形（{@code /api/posts/{id}}）で記録する. 投稿 ID・handle・クエリ文字列は残さない.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

  /** リクエスト ID を返す応答ヘッダー. 問い合わせ時にこの値でログを検索する. */
  public static final String REQUEST_ID_HEADER = "X-Request-Id";
  /** コントローラーに届かなかったリクエスト（入口で 401 になった、など）のルート. */
  static final String UNMATCHED_ROUTE = "(unmatched)";
  /** アクセスログのイベント名. */
  static final String EVENT_NAME = "http.request";

  private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String requestId = UUID.randomUUID().toString();
    long start = System.nanoTime();
    MDC.put(LogFields.REQUEST_ID, requestId);
    response.setHeader(REQUEST_ID_HEADER, requestId);
    boolean failed = false;
    try {
      chain.doFilter(request, response);
    } catch (Throwable e) {
      // ここまで例外が届くのは想定外のエラー（コントローラーの例外は GlobalExceptionHandler で応答になる）
      failed = true;
      throw e;
    } finally {
      int status = failed ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus();
      writeAccessLog(request, status, System.nanoTime() - start);
      MDC.remove(LogFields.REQUEST_ID);
    }
  }

  private void writeAccessLog(HttpServletRequest request, int status, long durationNanos) {
    String route = route(request);
    LoggingEventBuilder event = log.atInfo()
        .addKeyValue(LogFields.EVENT, EVENT_NAME)
        .addKeyValue(LogFields.HTTP_METHOD, request.getMethod())
        .addKeyValue(LogFields.HTTP_ROUTE, route)
        .addKeyValue(LogFields.HTTP_STATUS, status)
        .addKeyValue(LogFields.DURATION, durationNanos);
    Object userId = request.getAttribute(LogFields.USER_ID);
    if (userId != null) {
      event = event.addKeyValue(LogFields.USER_ID, userId);
    }
    event.log("{} {} {} {}ms",
        request.getMethod(), route, status, Duration.ofNanos(durationNanos).toMillis());
  }

  /** Spring MVC が選んだルートのひな形. コントローラーに届いていなければ (unmatched). */
  private static String route(HttpServletRequest request) {
    Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
    return pattern != null ? pattern.toString() : UNMATCHED_ROUTE;
  }
}
