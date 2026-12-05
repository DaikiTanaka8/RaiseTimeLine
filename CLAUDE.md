# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## プロジェクト概要

RaiseTimeLine は X（旧 Twitter）風のテキストベース SNS（RaiseTech 中級編の学習用）。複数ユーザーが使う前提で、投稿・コメント・いいね・フォロー・画像投稿・ユーザー検索ができる。

**差別化ポイント（変更・追加してはいけない）:**
- インプレッション数（表示回数・閲覧数）は**画面に表示せず、DB・ログにも保持しない**
- リポスト（リツイート・引用）機能は**作らない**

現在は**実装フェーズ**。`backend/` と `frontend/` は認証（F01・F02）、投稿作成（F05）、投稿編集・削除（F06）、タイムライン（F07。新着バナー付き）、投稿詳細（F08）、コメント（F09・F10）、いいね（F11）、プロフィール表示・編集（F03・F04）、画像アップロード（F12）、フォロー（F13・F14）、ユーザー検索（F15）まで、F01〜F15 をすべて実装済み。`infra/` は未着手。

## ドキュメント（仕様の正）

実装前に必ず該当するドキュメントを読むこと。仕様はドキュメントが正で、コードと食い違う場合は先にドキュメントを直す。

| ドキュメント | 内容 |
|-------------|------|
| `要件定義書.md` | 概要・差別化ポイント・スコープ・用語 |
| `docs/機能一覧.md` | 機能 F01〜F15 と画面・API・テーブルの対応表 |
| `docs/機能定義書/F01〜F15-*.md` | 機能単位の詳細（入力・処理フロー・エラー・受け入れ条件）。新規は `_テンプレート.md` を使う |
| `docs/機能要件.md` | 非機能要件・ユースケース・共通業務ルール（R01〜） |
| `docs/画面設計.md` | 画面 S01〜S09・遷移図 |
| `docs/DB設計.md` | ER 図・カラム定義・制約・インデックス |
| `docs/API設計.md` | REST API 一覧 |
| `docs/api/openapi.yaml` | 実装から自動生成した API 仕様（参照資料。正は `API設計.md`。`mvn test` で再生成し、手で編集しない） |
| `docs/テスト計画.md` | テストの方針・テスト設計技法（ブラックボックス／ホワイトボックス）・境界値・カバレッジ目標・機能とテストの対応表 |
| `docs/技術スタック.md` | 使用技術・バージョン |
| `docs/インフラ構成.md` | AWS 構成図・セキュリティグループ・未決事項 |
| `docs/運用設計.md` | 運用体制・サービスレベルの目安・定常作業・デプロイ・バックアップ・秘密情報の管理 |
| `docs/ログ設計.md` | 構造化ログ（JSON）の項目・イベント一覧・出してはいけない情報・Datadog 連携の手順 |
| `docs/運用監視.md` | 監視項目・閾値・アラート・ダッシュボード |
| `docs/障害対応フロー.md` | 重大度・対応の流れ・切り分け・障害ごとの対応・事後レビュー |

### ドキュメントの更新ルール

- 機能・画面・API・テーブルを変更したら、関連ドキュメントを**同じ PR で**更新する（特に `機能一覧.md` の対応表）
- API を変更したら `cd backend && mvn test` で `docs/api/openapi.yaml` を再生成し、同じ PR でコミットする
- ID 体系: 機能 `F`、画面 `S`、ユースケース `UC`、業務ルール `R`。番号は再利用しない
- 改訂したら `要件定義書.md` の改訂履歴に追記する
- ファイル名は日本語、章番号付き、表中心（TaskManagement と同じ書き方）

## 技術スタック

TaskManagement と同一バージョン（詳細は `docs/技術スタック.md`）。ただし DB アクセスは MyBatis。

- **バックエンド:** Java 25 + Spring Boot 4.0.x, Maven, **MyBatis**（Spring Data JPA・jOOQ は使わない）, Flyway, Spring Security + jjwt（アクセストークン JWT 15 分＋リフレッシュトークン 7 日を HttpOnly Cookie で保持）
- **テスト:** JUnit 5 + Mockito（Service 単体）、`@MybatisTest`（Mapper）、`@SpringBootTest` + MockMvc（結合）、JaCoCo（カバレッジ）。DB は Testcontainers の使い捨て PostgreSQL（H2 は使わない。理由は `docs/テスト計画.md` 3 章）。フロントエンドは Vitest + Testing Library + MSW（E2E は対象外）
- **フロントエンド:** React 19 + Vite（Next.js は対象外）, axios, react-router 7
- **データベース:** PostgreSQL
- **インフラ:** AWS（ALB + EC2 + RDS + S3）、Terraform。SSH は開けず SSM で接続

## プロジェクト構成

```
RaiseTimeLine/
├── backend/          # Spring Boot アプリケーション
│   ├── src/main/java/com/raisetimeline/
│   │   ├── controller/   # REST コントローラー
│   │   ├── service/      # ビジネスロジック
│   │   ├── mapper/       # MyBatis Mapper インターフェース
│   │   ├── entity/       # テーブルの 1 行を表すクラス
│   │   ├── dto/          # リクエスト/レスポンス DTO（record）
│   │   ├── security/     # JWT・ログイン Cookie・認証フィルター
│   │   ├── exception/    # 例外と共通エラー応答への変換
│   │   ├── logging/      # 構造化ログ（Datadog 向け JSON）・リクエスト ID・アクセスログ
│   │   └── config/       # Security・S3 などの設定
│   ├── src/main/resources/
│   │   ├── application.properties
│   │   ├── mapper/       # MyBatis の SQL（*.xml）
│   │   └── db/migration/ # Flyway マイグレーションファイル
│   └── pom.xml
├── frontend/         # React アプリケーション
│   └── src/
│       ├── api/          # axios（401 時の自動リフレッシュ）と API 呼び出し
│       ├── auth/         # ログイン状態（AuthContext）
│       ├── components/   # 共通部品・ルートガード
│       ├── pages/        # 画面（S01〜S09）
│       ├── utils/        # 文字数・日付・入力チェックなどの関数
│       └── test/         # テスト用の部品（MSW の模擬サーバー・表示用の関数・テストデータ）。テスト本体は対象の隣の *.test.js(x)
├── infra/            # Terraform
├── prototype/        # HTML/CSS/JS だけの画面モック（index.html を直接開く。本実装には流用しない）
├── docs/             # 設計ドキュメント
├── docker-compose.yml # ローカル開発用 PostgreSQL（ホスト側ポート 5433）と S3Mock（S3 互換、ポート 9090）
├── .env.example      # .env のひな形（DB 接続情報・JWT_SECRET・S3 の接続先。.env はコミットしない）
└── .claude/          # スラッシュコマンド・フック設定
```

## バックエンドのコマンド

```bash
# 初回のみ: .env を作り、JWT_SECRET に openssl rand -base64 48 の結果を設定する
cp .env.example .env
docker compose up -d         # ローカル DB（PostgreSQL 17、ポート 5433）と S3Mock（ポート 9090）を起動

cd backend
mvn spring-boot:run          # 開発サーバー起動（ポート 8080）
mvn test                     # 全テスト実行（Testcontainers で PostgreSQL と S3Mock を起動するので Docker が必要）
mvn verify                   # 全テスト＋カバレッジ（JaCoCo）の閾値チェック
mvn test -Dtest='ClassName*' # 特定のテストクラスのみ実行（@Nested も含めるため末尾に *）
mvn clean package            # JAR ビルド
```

API 仕様書（Swagger）: 起動中は `http://localhost:8080/swagger-ui.html` で確認・試し打ちできる（`/api/auth/login` を実行すると以降は Cookie が自動で送られる）。説明文はコントローラー・DTO の Javadoc から作るので、API を変えたら Javadoc・`@Tag`・`@ApiErrorResponse` も合わせて直す。書き方は `docs/API設計.md` 4 章

## フロントエンドのコマンド

```bash
cd frontend
npm install
npm run dev                  # 開発サーバー起動（ポート 5173）。/api は 8080 へプロキシ
npm run lint                 # ESLint
npm run build                # 本番ビルド（dist/）
npm test                     # 単体テスト（Vitest + Testing Library. API は MSW で模擬するのでバックエンドは不要）
npm run coverage             # テスト＋カバレッジの閾値チェック
```

## データベース

テーブルは `users` / `posts` / `post_images` / `uploads` / `comments` / `likes` / `follows` / `refresh_tokens` の 8 つ（詳細は `docs/DB設計.md`）。

- 主キーは `BIGINT`（自動採番）。`likes` は `(user_id, post_id)`、`follows` は `(follower_id, followee_id)` が複合主キー
- 日時は UTC で保存
- いいね数・コメント数は列に持たず `COUNT` で集計する
- **閲覧数・インプレッションの列やテーブルは作らない**
- スキーマ変更は必ず Flyway のマイグレーションで行う（既存の `V*__*.sql` は書き換えない）。テーブルは機能を実装するときに追加する（V1 は users のみ）
- SQL は MyBatis の XML マッパー（`resources/mapper/*.xml`）に書き、値は必ず `#{}` で渡す（`${}` は使わない）

## 実装時の注意（セキュリティ・仕様）

- 編集・削除は API 側で必ず本人確認する（UI で隠すだけにしない）。`user_id` はリクエストではなくログイン情報から決める
- メールアドレスは本人以外に返さない。ユーザー検索の対象にも含めない
- 画像は拡張子ではなく中身（MIME）で検証し、ファイル名は UUID に置き換える。S3 バケットは非公開で、表示は署名付き URL。アップロードは `uploads` に記録し、本人・用途が一致するキーだけ投稿やアイコンに紐づける
- S3 の削除は DB のコミット後に行い、失敗してもログに残すだけにする（R15）
- パスワードは BCrypt。DB パスワード・JWT 秘密鍵・AWS 認証情報・`terraform.tfstate`・`*.tfvars` は Git にコミットしない
- いいね・フォローは冪等（二重実行してもエラーにせず、件数は二重に増えない）
- 一覧はカーソル方式のページング（1 回 20 件）。N+1 を避けて件数・いいね済み状態をまとめて取得する
- ログは `docs/ログ設計.md` に従う。運用で追う出来事は `evt.name` 付きの構造化ログにし（項目名は `LogFields`）、メールアドレス・パスワード・トークン・本文・実際の URL（投稿 ID・handle 入り）は出さない。アクセスログはルートのひな形で記録する（閲覧数をログでも集計できないように）

## GitHub ワークフロールール（厳守）

### 大原則
- **main ブランチへの直接プッシュは絶対禁止**
- 作業は必ずイシュー起票 → ブランチ作成 → PR → レビュー → マージの順で行う
- ドキュメントのみの変更も同じ手順で行う（`docs` ラベル）
- 初回コミット（要件定義・設計ドキュメントの確認用）のみ例外として main に直接コミット済み。**以降は例外なし**

### イシュー登録ルール
- 作業を始める前に必ずイシューを登録する
- タイトルは日本語で、何をするかが一目でわかるように書く
- ラベルを必ず1つ以上付ける（下記参照）
- 作業内容・完了条件を本文に記載する

### ラベル一覧
| ラベル | 用途 |
|--------|------|
| `feature` | 新機能の追加 |
| `bug` | バグ修正 |
| `refactor` | リファクタリング |
| `docs` | ドキュメント更新 |
| `test` | テスト追加・修正 |
| `chore` | 依存関係更新・設定変更など |

### ブランチ命名規則
```
{type}/#{issue番号}-{内容を英語で短く}
```
例：
- `feature/#5-post-create-api`
- `bug/#12-fix-like-count`
- `docs/#3-update-search-spec`

### プルリクエストルール
- タイトルは `[#イシュー番号] 日本語でやったこと` の形式
- 本文に `Closes #イシュー番号` を記載してイシューと紐付ける
- main への直接プッシュは禁止（ブランチ保護により強制。管理者にも適用）
- CI（バックエンド・フロントエンド）が成功しないとマージできない（ブランチ保護の必須チェック。設定の一覧は `docs/テスト計画.md` 9.2）

### Claude Code での作業手順
1. `gh issue create` でイシューを起票
2. `git checkout -b feature/#N-description` でブランチ作成
3. 実装・コミット
4. `gh pr create` でPRを作成
5. CI（GitHub Actions. `.github/workflows/ci.yml`）が成功したことを確認する（`gh pr checks`）。失敗したら直して push し直す
6. PRをマージしてブランチを削除

### コミットメッセージ規則
フォーマット: `{type}: {日本語で内容を簡潔に}`

| type | 用途 |
|------|------|
| `feat` | 新機能の追加 |
| `fix` | バグ修正 |
| `refactor` | リファクタリング |
| `docs` | ドキュメント更新 |
| `test` | テスト追加・修正 |
| `chore` | 依存関係更新・設定変更など |

例：
- `feat: 投稿作成APIを追加`
- `fix: いいね数が二重に増える問題を修正`
- `docs: ユーザー検索の仕様を更新`

## サーバー起動ルール（厳守）

### 使用ポート
| サーバー | ポート |
|---------|--------|
| バックエンド（Spring Boot） | 8080 |
| フロントエンド（Vite） | 5173 |

### ポート競合時の対応（必須）

サーバーを起動する前に必ずポートの使用状況を確認し、**競合している場合は既存プロセスを停止してから起動すること。**
別ポートで一時的に起動することは禁止。必ず上記の指定ポートで起動すること。

```bash
# バックエンド起動（ポート 8080）
lsof -ti:8080 | xargs kill -9 2>/dev/null || true
cd backend && mvn spring-boot:run

# フロントエンド起動（ポート 5173）
lsof -ti:5173 | xargs kill -9 2>/dev/null || true
cd frontend && npm run dev
```

`/start-backend`・`/start-frontend` のスラッシュコマンドでも起動できる（`.claude/commands/`）。

## Claude Code への必須ルール（絶対に守ること）

以下のルールはいかなる場合も例外なく守ること。

1. **コードやドキュメントの変更を伴う作業は必ずイシューを起票してから始める**
2. **作業は必ず専用ブランチを切って行う（main ブランチへの直接コミット・プッシュは絶対禁止）**
3. **ブランチ名は命名規則 `{type}/#{issue番号}-{英語で内容}` に従う**
4. **実装完了後は必ず PR を作成する（main への直接マージ禁止）**
5. **コミットメッセージは上記の規則に従い日本語で記載する**
6. **サーバー起動前にポート競合を確認し、競合があれば既存プロセスを停止してから指定ポートで起動する**
7. **インプレッション（閲覧数）の保持・表示、リポスト機能を追加しない**
8. **仕様を変えるときは、先に該当ドキュメントを更新（または同じ PR で更新）する**

## API 設計

ベースURL: `http://localhost:8080/api`（本番は ALB の DNS 名 + `/api`）。詳細は `docs/API設計.md`。

| メソッド | パス | 説明 |
|---------|------|------|
| POST | /auth/signup | 新規登録 |
| POST | /auth/login | ログイン |
| POST | /auth/refresh | アクセストークンの再発行 |
| POST | /auth/logout | ログアウト |
| GET | /auth/me | ログイン中の自分の情報 |
| GET | /users/{handle} | プロフィール取得 |
| GET | /users/{handle}/posts | ユーザーの投稿一覧 |
| PUT | /users/me | プロフィール更新 |
| GET | /users/search | ユーザー検索 |
| POST / DELETE | /users/{handle}/follow | フォロー / 解除 |
| GET | /users/{handle}/following | フォロー中一覧 |
| GET | /users/{handle}/followers | フォロワー一覧 |
| GET | /posts | タイムライン（`tab=all` / `following`） |
| GET | /posts/new-count | タイムラインの新着件数（`since` より新しい自分以外の投稿） |
| POST | /posts | 投稿作成 |
| GET | /posts/{id} | 投稿詳細 |
| PUT / DELETE | /posts/{id} | 投稿編集 / 削除（本人のみ） |
| GET / POST | /posts/{id}/comments | コメント一覧 / 投稿 |
| PUT / DELETE | /comments/{id} | コメント編集 / 削除（本人のみ） |
| POST / DELETE | /posts/{id}/like | いいね / 解除 |
| POST | /images | 画像アップロード |
