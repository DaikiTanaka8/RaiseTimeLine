package com.raisetimeline.logging;

/**
 * 構造化ログの項目名（docs/ログ設計.md 3 章）. Datadog の標準属性の名前に合わせる.
 *
 * <p>名前の「.」は JSON の階層になる（例: {@code http.method} → {@code {"http":{"method":...}}}）.
 * 項目を追加するときは先にログ設計.md を更新する. メールアドレス・パスワード・トークン・本文は項目にしない.
 */
public final class LogFields {

  /** イベント名（何が起きたか）. 一覧は docs/ログ設計.md 4 章. */
  public static final String EVENT = "evt.name";
  /** リクエスト ID. 1 つのリクエストの間に出たログすべてに付く. 応答ヘッダー X-Request-Id と同じ値. */
  public static final String REQUEST_ID = "http.request_id";
  /** ログイン中のユーザーの users.id. */
  public static final String USER_ID = "usr.id";
  /** HTTP メソッド. */
  public static final String HTTP_METHOD = "http.method";
  /** ルートのひな形（例: /api/posts/{id}）. 実際のパス（ID・handle 入り）は記録しない. */
  public static final String HTTP_ROUTE = "http.route";
  /** HTTP 状態コード. */
  public static final String HTTP_STATUS = "http.status_code";
  /** 処理時間（ナノ秒. Datadog の duration の単位）. */
  public static final String DURATION = "duration";
  /** 画像の保存キー（S3）. */
  public static final String IMAGE_KEY = "image.key";
  /** 定期処理で削除した件数. */
  public static final String JOB_DELETED_COUNT = "job.deleted_count";
  /** 定期処理で失敗した件数. */
  public static final String JOB_FAILED_COUNT = "job.failed_count";

  private LogFields() {
  }
}
