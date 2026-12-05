# API設計

ベース URL: 開発 `http://localhost:8080/api` ／ 本番 `http://<ALB の DNS 名>/api`（nginx が `/api` を Spring Boot へ中継）

## 1. 共通仕様

| 項目 | 内容 |
|------|------|
| 形式 | JSON（画像アップロードのみ `multipart/form-data`） |
| 認証 | ログイン時にアクセストークン（JWT・15 分）とリフレッシュトークン（7 日）を **HttpOnly の Cookie** で発行。「認証」列が ○ の API はアクセストークンがない・期限切れだと 401。フロントは 401 を受けたら `POST /auth/refresh` で再発行して 1 回だけ再送する |
| ページング | カーソル方式。`?cursor=<不透明な文字列>` を指定し、レスポンスの `nextCursor` が `null` なら末尾。1 回 20 件。応答は `{ "items": [...], "nextCursor": "..." }` の形 |
| 日時 | ISO 8601（UTC）。例: `2026-11-24T12:00:00Z` |
| エラー | [機能要件](機能要件.md) の共通形式 |
| 非公開情報 | レスポンスに `email`・`password_hash` は含めない（`GET /auth/me` の自分自身のみ `email` を返す） |
| リクエスト ID | すべての応答に `X-Request-Id` ヘッダー（UUID）を付ける。毎回サーバーで発行し、リクエストで送られた値は使わない。問い合わせ・障害調査でログを探す手がかり（[ログ設計](ログ設計.md) 1 章） |
| 反映の考え方 | 一覧系は呼び出し時点の最新状態を返す（リアルタイム配信は行わない）。タイムラインのみ、フロントが 30 秒ごとに `GET /posts/new-count` で新着件数を確認する（F07） |

### 投稿オブジェクト（`Post`）

```json
{
  "id": 101,
  "body": "今日の勉強メモ",
  "images": [{ "url": "https://...署名付きURL...", "sortOrder": 0 }],
  "author": { "handle": "tanaka", "displayName": "田中", "avatarUrl": "https://..." },
  "createdAt": "2026-11-24T12:00:00Z",
  "edited": false,
  "likeCount": 12,
  "commentCount": 3,
  "likedByMe": true
}
```

`likeCount` / `commentCount` は**全ユーザー分**の件数。`likedByMe` はリクエストしたユーザー自身がいいね済みかどうか。
**閲覧数（viewCount・impressions）は含めない。**

### コメントオブジェクト（`Comment`）

```json
{
  "id": 501,
  "body": "いいですね！",
  "author": { "handle": "sato", "displayName": "佐藤", "avatarUrl": null },
  "createdAt": "2026-11-24T12:30:00Z",
  "edited": false
}
```

`author` は投稿オブジェクトと同じ形（`email` は含めない）。`edited` は作成後に編集されたかどうか（R08）。

### ユーザーオブジェクト（`User`）

```json
{
  "handle": "tanaka",
  "displayName": "田中",
  "bio": "自己紹介",
  "avatarUrl": "https://...",
  "followingCount": 5,
  "followerCount": 8,
  "followedByMe": false,
  "createdAt": "2026-11-20T09:00:00Z"
}
```

`email` は含めない（本人のプロフィールでも同じ）。`followingCount` / `followerCount` は全ユーザー分の件数。`followedByMe` は**リクエストしたユーザー自身から見た**フォロー状態（自分自身なら常に `false`）。`createdAt` は登録日時（S05 の「登録日」）。

---

## 2. エンドポイント一覧

### 認証・ユーザー

| メソッド | パス | 認証 | 説明 | 機能 |
|---------|------|------|------|------|
| POST | /auth/signup | - | 新規登録（成功時に自動ログイン）。409: メール／handle 重複 | F01 |
| POST | /auth/login | - | ログイン（Cookie を発行）。401: 認証失敗 | F02 |
| POST | /auth/refresh | - | リフレッシュトークン Cookie でアクセストークンとリフレッシュトークンを再発行（ローテーション）。204。401: リフレッシュトークンがない・無効・期限切れ・使用済み。ボディは空の `{}`（JSON 限定。それ以外は 415） | F02 |
| POST | /auth/logout | - | ログアウト（リフレッシュトークンを DB から削除し、両方の Cookie を破棄）。未ログインでも 204（冪等）。ボディは空の `{}`（JSON 限定。それ以外は 415） | F02 |
| GET | /auth/me | ○ | ログイン中の自分の情報 | F02 |
| GET | /users/{handle} | ○ | プロフィール取得（`User`）。handle が存在しなければ 404 | F03 |
| GET | /users/{handle}/posts | ○ | そのユーザーの投稿一覧（新しい順、カーソル）。応答は `{ items: Post[], nextCursor }`。handle が存在しなければ 404 | F03 |
| PUT | /users/me | ○ | プロフィール更新。`{ displayName, bio, avatarKey, removeAvatar }`（JSON 限定）。200 と `User`。`avatarKey` は自分が `purpose=avatar` でアップロードしたキー（それ以外は 400「画像が不正です」）。`removeAvatar: true` で既定アイコンに戻す（`avatarKey` との同時指定は 400）。古いアイコンは S3 からも削除する | F04 |
| GET | /users/search | ○ | ユーザー検索。`q`（任意。前後の空白と先頭の `@` を除いて 1〜50 文字）・`cursor`。handle・表示名の部分一致（大文字小文字を区別しない。メールは対象外）で、handle の完全一致 → 前方一致 → その他の順（同順位は登録日時の新しい順）。`q` が空なら新規ユーザー一覧（登録日時の新しい順）。自分は含めない。応答は `{ items: User[], nextCursor }`。`q` が 51 文字以上は 400（`fieldErrors` の `q`） | F15 |

### 投稿

| メソッド | パス | 認証 | 説明 | 機能 |
|---------|------|------|------|------|
| GET | /posts | ○ | タイムライン。`tab=all`（既定）または `tab=following`、`cursor`。応答は `{ items: Post[], nextCursor, newestCursor }`。`newestCursor` は cursor 未指定のときの先頭投稿の位置（新着確認の基準） | F07 |
| GET | /posts/new-count | ○ | 新着件数。`tab`・`since`（`newestCursor` の値。未指定なら全件が対象）。`since` より新しい**自分以外**の投稿の件数を `{ count }` で返す（最大 100） | F07 |
| POST | /posts | ○ | 投稿作成。`{ body, imageKeys[] }`。201 と `Post`。`imageKeys` は自分が `purpose=post` でアップロードした未使用のキー（0〜4 件、配列の順が表示順） | F05 |
| GET | /posts/{id} | ○ | 投稿詳細（`Post`）。存在しない（ID が数値でない場合も含む）と 404 | F08 |
| PUT | /posts/{id} | ○ | 投稿編集（本人のみ）。`{ body }`。200 と `Post`。画像の差し替えは不可。画像付きの投稿は本文を空にできる。本文が変わらなければ `edited` は変わらない | F06 |
| DELETE | /posts/{id} | ○ | 投稿削除（本人のみ。画像・コメント・いいねも削除）。204 | F06 |

### コメント

| メソッド | パス | 認証 | 説明 | 機能 |
|---------|------|------|------|------|
| GET | /posts/{id}/comments | ○ | コメント一覧（古い順、カーソル）。応答は `{ items: Comment[], nextCursor }`。投稿がなければ 404 | F08, F09 |
| POST | /posts/{id}/comments | ○ | コメント投稿。`{ body }`。201 と `Comment`。投稿者は**ログイン中のユーザー**（ボディの値は使わない） | F09 |
| PUT | /comments/{id} | ○ | コメント編集（本人のみ）。`{ body }`。200 と `Comment`。本文が変わらなければ `edited` は変わらない | F10 |
| DELETE | /comments/{id} | ○ | コメント削除（本人のみ。投稿者でも他人のコメントは 403）。204 | F10 |

### いいね

| メソッド | パス | 認証 | 説明 | 機能 |
|---------|------|------|------|------|
| POST | /posts/{id}/like | ○ | いいねする。すでにいいね済みでも 200（冪等）。`{ likeCount, likedByMe }` を返す。ボディは空の `{}`（JSON 限定。それ以外は 415） | F11 |
| DELETE | /posts/{id}/like | ○ | いいねを外す。未いいねでも 200（冪等）。`{ likeCount, likedByMe }` を返す | F11 |

### フォロー

| メソッド | パス | 認証 | 説明 | 機能 |
|---------|------|------|------|------|
| POST | /users/{handle}/follow | ○ | フォローする。すでにフォロー済みでも 200（冪等）。`{ followedByMe, followerCount }` を返す。自分自身は 400、handle が存在しなければ 404。ボディは空の `{}`（JSON 限定。それ以外は 415） | F13 |
| DELETE | /users/{handle}/follow | ○ | フォロー解除。未フォローでも 200（冪等）。`{ followedByMe, followerCount }` を返す。自分自身は 400、handle が存在しなければ 404 | F13 |
| GET | /users/{handle}/following | ○ | フォロー中一覧（フォロー日時の新しい順、カーソル）。応答は `{ items: User[], nextCursor }` | F14 |
| GET | /users/{handle}/followers | ○ | フォロワー一覧（フォロー日時の新しい順、カーソル）。応答は `{ items: User[], nextCursor }` | F14 |

### 画像

| メソッド | パス | 認証 | 説明 | 機能 |
|---------|------|------|------|------|
| POST | /images | ○ | 画像を 1 枚アップロードし、200 と `{ imageKey, url }` を返す。`multipart/form-data` で `file`（jpeg / png / gif / webp、5MB 以下。中身で判定）と `purpose`（`post` / `avatar`）を送る。ヘッダー `X-Requested-With: XMLHttpRequest` が必須（ない場合は 403）。5MB 超は 413、対応外の形式は 415、ファイルなし・purpose 不正は 400 | F12 |

---

## 3. 補足

- パスの `{handle}` は大文字小文字を区別しない。
- **画像のアップロードは 2 段階**: ① `POST /images` で S3 に保存してキーを受け取る → ② `POST /posts` の `imageKeys` に指定。紐づけられなかった画像（途中でやめた投稿）は、アップロードから 24 時間後以降の定期処理で S3 と DB から削除する（F12）。
- 画像 URL は有効期限 1 時間の署名付き URL。表示のたびに API が生成する。期限切れの場合は投稿・ユーザーを取得し直すと新しい URL が返る。
- 他人のリソースへの更新・削除は 403、存在しない（または削除済み）リソースは 404。

---

## 4. 自動生成の API リファレンス（Swagger）

実装（コントローラー・DTO）から OpenAPI 仕様を自動生成する。**仕様の正はこの文書**で、自動生成物は「実装がこの文書どおりか」を確かめるための参照資料として使う。食い違いを見つけたら、先にこの文書を直してから実装を合わせる。

| 項目 | 内容 |
|------|------|
| 生成ツール | springdoc-openapi（Swagger UI 同梱）。説明文はコントローラー・DTO の Javadoc から自動で取り込む（therapi-runtime-javadoc） |
| Swagger UI | 開発時 `http://localhost:8080/swagger-ui.html`（バックエンドに直接アクセスする。Vite の 5173 ではない） |
| 仕様（JSON / YAML） | `http://localhost:8080/v3/api-docs`（`.yaml` を付けると YAML） |
| リポジトリ内の生成物 | `docs/api/openapi.yaml`。**手で編集しない** |
| 再生成 | `cd backend && mvn test`（`OpenApiDocumentTest` が書き出す）。API を変えたら再生成したファイルも同じ PR でコミットする |
| テストでの確認 | API 一覧（本書 2 章）と一致すること、ログイン不要の 4 API 以外は Cookie 認証が必要なこと、閲覧数・リポストの項目や API がないこと、`email` を含む応答は `MeResponse`（`GET /auth/me` など自分自身の情報）だけであること |
| 本番 | 環境変数 `API_DOCS_ENABLED=false` で無効にする（`/v3/api-docs`・`/swagger-ui` は 404） |

### Swagger UI での試し打ち

| 手順 | 内容 |
|------|------|
| 1. ログイン | 「認証」の `POST /api/auth/signup` または `POST /api/auth/login` を Try it out で実行する。HttpOnly Cookie が発行され、以降のリクエストにはブラウザが自動で付ける（[Authorize] の入力は不要） |
| 2. ボディを使わない API | いいね・フォロー・再発行・ログアウトは、あらかじめ入っている空の `{}` のまま実行する（JSON 限定。ボディなしだと 415） |
| 3. 画像アップロード | `X-Requested-With` に `XMLHttpRequest` を入力する（ないと 403）。`purpose` は `post` または `avatar` |
| 4. 期限切れ | 15 分たつと 401 になるので `POST /api/auth/refresh` を実行する |

### 実装側での書き方

| 書くもの | 方法 |
|---------|------|
| API・項目の説明 | コントローラーのメソッド・DTO の Javadoc に書く（1 文目が summary になる）。パラメータは `@param` |
| グループ | コントローラーに `@Tag(name = OpenApiConfig.TAG_POST)` など |
| ログイン不要の API | メソッドに空の `@SecurityRequirements` |
| エラー応答 | `@ApiErrorResponse(status = 404, description = "投稿が存在しない")`。401（ログイン必須の API）と 400（リクエストボディがある API）は自動で付く |
| 既定と違う成功応答 | `@ApiResponse(responseCode = "201", ...)`（`ResponseEntity` で状態コードを決めている API） |
