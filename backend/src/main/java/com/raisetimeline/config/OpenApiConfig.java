package com.raisetimeline.config;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.method.HandlerMethod;

/**
 * API 仕様書（OpenAPI）の設定. 開発時は /swagger-ui.html で確認でき、
 * テスト（OpenApiDocumentTest）が docs/api/openapi.yaml に書き出す.
 *
 * <p>説明文はコントローラー・DTO の Javadoc から自動で作る（therapi-runtime-javadoc）.
 * 仕様の正は docs/API設計.md で、この仕様書は実装から作った参照資料.
 */
@Configuration
public class OpenApiConfig {

  /** タグ（Swagger UI のグループ）. この順に表示する. */
  public static final String TAG_AUTH = "認証";
  public static final String TAG_USER = "ユーザー";
  public static final String TAG_POST = "投稿";
  public static final String TAG_COMMENT = "コメント";
  public static final String TAG_LIKE = "いいね";
  public static final String TAG_FOLLOW = "フォロー";
  public static final String TAG_IMAGE = "画像";

  /** ログイン Cookie（アクセストークン）による認証. */
  static final String COOKIE_AUTH = "cookieAuth";

  private static final String ERROR_RESPONSE_REF = "#/components/schemas/ErrorResponse";
  private static final String JSON = org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

  private static final String DESCRIPTION = """
      X 風のテキスト SNS「RaiseTimeLine」の REST API.

      **この仕様書は実装から自動生成した参照資料です。仕様の正は `docs/API設計.md` です。**

      - 認証: `POST /api/auth/login`（または signup）が HttpOnly Cookie `access_token`（15 分）と
        `refresh_token`（7 日）を発行する. 以降は Cookie が自動で送られる. 401 のときは
        `POST /api/auth/refresh` で再発行して 1 回だけ再送する
      - 状態を変える API は JSON 限定（CSRF 対策. それ以外は 415）. ボディを使わない API も空の `{}` を送る.
        画像アップロードのみ multipart/form-data で、ヘッダー `X-Requested-With: XMLHttpRequest` が必須
      - 一覧はカーソル方式のページング（1 回 20 件）. 応答の `nextCursor` を次の `cursor` に渡す.
        `null` なら末尾
      - 日時は ISO 8601（UTC）. エラーは共通形式 `ErrorResponse`
      - 閲覧数（インプレッション）とリポストは扱わない（差別化ポイント）
      """;

  /** 仕様書の基本情報・認証方式・タグ. */
  @Bean
  public OpenAPI openApi() {
    return new OpenAPI()
        .info(new Info()
            .title("RaiseTimeLine API")
            .version("v1")
            .description(DESCRIPTION))
        // 生成する YAML が実行環境の URL に左右されないよう、相対パスに固定する
        .servers(List.of(new Server().url("/").description("画面と同じオリジン")))
        .components(new Components().addSecuritySchemes(COOKIE_AUTH, new SecurityScheme()
            .type(SecurityScheme.Type.APIKEY)
            .in(SecurityScheme.In.COOKIE)
            .name("access_token")
            .description("ログイン・登録で発行されるアクセストークン（JWT）. "
                + "Swagger UI では先に POST /api/auth/login を実行すると、以降は自動で送られる")))
        // 既定はログイン必須. ログイン不要の API には空の @SecurityRequirements を付ける
        .addSecurityItem(new SecurityRequirement().addList(COOKIE_AUTH))
        .tags(List.of(
            new Tag().name(TAG_AUTH).description("F01 ユーザー登録・F02 ログイン／ログアウト"),
            new Tag().name(TAG_USER)
                .description("F03 プロフィール表示・F04 プロフィール編集・F14 フォロー一覧・F15 ユーザー検索"),
            new Tag().name(TAG_POST)
                .description("F05 投稿作成・F06 投稿編集削除・F07 タイムライン・F08 投稿詳細"),
            new Tag().name(TAG_COMMENT).description("F08 コメント一覧・F09 コメント投稿・F10 コメント編集削除"),
            new Tag().name(TAG_LIKE).description("F11 いいね"),
            new Tag().name(TAG_FOLLOW).description("F13 フォロー"),
            new Tag().name(TAG_IMAGE).description("F12 画像アップロード")));
  }

  /**
   * 実装からは読み取れない共通の内容を各 API に足す.
   *
   * <ul>
   *   <li>operationId を「コントローラー名＋メソッド名」（例: postCreate）にする. 既定のメソッド名だけだと
   *       重複したときに delete_1 のような番号が付き、読み込み順で変わってしまう</li>
   *   <li>ボディを使わない JSON 限定の API（いいね・フォロー・再発行・ログアウト）に、空の {} のボディ.
   *       ないと Swagger UI が Content-Type を付けずに送り、415 になる</li>
   *   <li>リクエストボディがある API に 400（入力値の不正）</li>
   *   <li>ログイン必須の API に 401（未ログイン・期限切れ）</li>
   *   <li>{@link ApiErrorResponse} で指定したエラー</li>
   * </ul>
   */
  @Bean
  public OperationCustomizer commonResponsesCustomizer() {
    return (operation, handlerMethod) -> {
      operation.setOperationId(operationId(handlerMethod));
      ApiResponses responses = operation.getResponses();
      if (operation.getRequestBody() != null) {
        addError(responses, 400, "入力値が不正（VALIDATION_ERROR など）");
      } else if (consumesJson(handlerMethod)) {
        operation.setRequestBody(emptyJsonBody());
      }
      if (requiresLogin(handlerMethod)) {
        addError(responses, 401, "未ログイン・アクセストークンの期限切れ");
      }
      for (ApiErrorResponse error : AnnotatedElementUtils.findMergedRepeatableAnnotations(
          handlerMethod.getMethod(), ApiErrorResponse.class)) {
        addError(responses, error.status(), error.description());
      }
      return operation;
    };
  }

  private static String operationId(HandlerMethod handlerMethod) {
    String resource = handlerMethod.getBeanType().getSimpleName().replace("Controller", "");
    String method = handlerMethod.getMethod().getName();
    return Character.toLowerCase(resource.charAt(0)) + resource.substring(1)
        + Character.toUpperCase(method.charAt(0)) + method.substring(1);
  }

  private static boolean consumesJson(HandlerMethod handlerMethod) {
    RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(
        handlerMethod.getMethod(), RequestMapping.class);
    return mapping != null && Arrays.asList(mapping.consumes()).contains(JSON);
  }

  private static boolean requiresLogin(HandlerMethod handlerMethod) {
    return !handlerMethod.hasMethodAnnotation(SecurityRequirements.class);
  }

  private static RequestBody emptyJsonBody() {
    Schema<Object> schema = new ObjectSchema();
    schema.setExample(Map.of());
    return new RequestBody()
        .required(true)
        .description("空の {} を送る（JSON 限定にすることで CSRF を防ぐ）")
        .content(new Content().addMediaType(JSON, new MediaType().schema(schema)));
  }

  /** 共通形式（ErrorResponse）のエラー応答を足す. 同じ状態コードがすでにあれば説明を書き足す. */
  private static void addError(ApiResponses responses, int status, String description) {
    String code = String.valueOf(status);
    ApiResponse existing = responses.get(code);
    if (existing != null) {
      existing.setDescription(existing.getDescription() + "／" + description);
      return;
    }
    responses.addApiResponse(code, new ApiResponse()
        .description(description)
        .content(new Content().addMediaType(JSON,
            new MediaType().schema(new Schema<>().$ref(ERROR_RESPONSE_REF)))));
  }
}
