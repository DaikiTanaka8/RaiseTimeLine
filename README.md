# RaiseTimeLine

X（旧 Twitter）風のテキストベース SNS Web アプリケーションです。投稿・コメント・いいね・フォローができ、タイムラインで投稿を読めます。RaiseTech 中級編の学習用に作成しています。

**インプレッション数（表示回数）を表示・保持せず、リポスト（リツイート）機能も持たない**ことを特徴としています。数字を気にせず、投稿そのものと、いいね・コメントによる反応に集中できる場を目指します。

> **現在のステータス: 要件定義・設計フェーズ**（コードは未着手）。設計ドキュメントは [docs/](docs/) にあります。

## 目次

- [特徴](#特徴)
- [機能](#機能)
- [技術スタック](#技術スタック)
- [プロジェクト構成](#プロジェクト構成)
- [セットアップ](#セットアップ)
- [API 設計](#api-設計)
- [DB 設計](#db-設計)
- [画面構成](#画面構成)
- [インフラ構成](#インフラ構成)
- [ドキュメント](#ドキュメント)
- [スコープ外](#スコープ外)

---

## 特徴

| 特徴 | 内容 |
|------|------|
| 複数ユーザー前提 | 受講生・個人が同時に使う前提で設計。第三者が他人の投稿にいいね・コメントでき、**全ユーザー分のいいね数・コメント数**が誰にでも見える |
| インプレッション非表示 | 表示回数・閲覧数は画面に出さず、**DB にも保持しない** |
| リポストなし | リツイート・引用は用意しない |
| フォロー中タイムライン | ユーザーを検索してフォローし、フォロー中ユーザーの投稿だけを見られる |
| 画像投稿 | 1 投稿につき最大 4 枚。画像は S3 に保存 |

---

## 機能

詳細は [docs/機能一覧.md](docs/機能一覧.md) と、機能単位の [機能定義書](docs/機能定義書/) を参照してください。

### アカウント

| No. | 機能 | 説明 |
|-----|------|------|
| F01 | ユーザー登録 | メール・パスワード・handle・表示名で登録する。登録後は自動ログイン |
| F02 | ログイン／ログアウト | メールとパスワードでログインする。アクセストークン（15 分）とリフレッシュトークン（7 日）を HttpOnly Cookie で保持 |
| F03 | プロフィール表示 | 表示名・アイコン・自己紹介・フォロー数・フォロワー数・投稿一覧を表示する |
| F04 | プロフィール編集 | 自分の表示名・自己紹介・アイコンを変更する（handle は変更不可） |

### 投稿・タイムライン

| No. | 機能 | 説明 |
|-----|------|------|
| F05 | 投稿作成 | 本文 280 字以内・画像 4 枚まで。本文か画像のどちらかは必須 |
| F06 | 投稿編集・削除 | 本人のみ。編集した投稿には「編集済み」を表示。削除でコメント・いいね・画像も削除 |
| F07 | タイムライン表示 | 「すべて」「フォロー中」の 2 タブ。新しい順、20 件ずつ無限スクロール |
| F08 | 投稿詳細表示 | 投稿の全文・画像と、コメント一覧（古い順）を表示する |

### 反応（第三者が行う操作）

| No. | 機能 | 説明 |
|-----|------|------|
| F09 | コメント投稿 | 投稿者以外の第三者も、任意の投稿にコメントできる（140 字以内・1 階層） |
| F10 | コメント編集・削除 | コメントした本人のみ |
| F11 | いいね／解除 | 1 ユーザー 1 投稿 1 回。**全ユーザー分のいいね数と、自分がいいね済みか**を表示する |

### 画像

| No. | 機能 | 説明 |
|-----|------|------|
| F12 | 画像アップロード | jpeg / png / gif / webp、1 枚 5MB 以下。S3 に保存し、署名付き URL で表示する |

### ユーザー同士のつながり

| No. | 機能 | 説明 |
|-----|------|------|
| F13 | フォロー／フォロー解除 | 片方向のフォロー。自分自身はフォローできない |
| F14 | フォロー・フォロワー一覧 | フォロー中／フォロワーをタブで切り替えて表示する |
| F15 | ユーザー検索 | handle・表示名の部分一致で検索し、結果からそのままフォローできる |

### 投稿カードに表示する情報

| 項目 | 内容 |
|------|------|
| 投稿者 | アイコン・表示名・@handle |
| 日時・編集済み | 投稿日時。編集した場合は「編集済み」 |
| 本文・画像 | 本文と画像（最大 4 枚） |
| いいね数 | **全ユーザー分**の件数と、自分がいいね済みかどうか |
| コメント数 | **全ユーザー分**の件数 |
| 表示しないもの | 閲覧数・インプレッション・リポストボタン |

### ユーザー検索の仕様（F15）

| 項目 | 仕様 |
|------|------|
| 検索対象 | `handle` と `display_name`（メールアドレス・自己紹介は対象外） |
| 一致方式 | 部分一致・大文字小文字を区別しない。先頭の `@` は無視 |
| 並び順 | handle 完全一致 → handle 前方一致 → その他（登録日時の新しい順） |
| 検索語が空のとき | 「新しく参加したユーザー」を表示（フォローの入口） |
| 結果の表示 | アイコン・表示名・@handle・自己紹介・フォローボタン（自分自身は除外） |

---

## 技術スタック

[TaskManagement](https://github.com/DaikiTanaka8/TaskManagement) と同じ構成です。詳細は [docs/技術スタック.md](docs/技術スタック.md) を参照してください。

| レイヤー | 技術 | バージョン |
|---------|------|-----------|
| フロントエンド | React | 19.2.5 |
| フロントエンド ビルドツール | Vite | 8.0.10 |
| HTTP クライアント | axios | 1.15.2 |
| ルーティング | react-router | 7.18.x |
| バックエンド | Spring Boot | 4.0.5 |
| バックエンド ランタイム | Java | 25 |
| DB アクセス | MyBatis（mybatis-spring-boot-starter） | 4.0.1 |
| DB マイグレーション | Flyway | 11.14.1 |
| 認証 | Spring Security + BCrypt | 7.0.x |
| JWT | jjwt（アクセストークン。リフレッシュトークンとともに HttpOnly Cookie で保持） | 0.13.0 |
| テスト用 DB | Testcontainers（PostgreSQL） | 2.0.4 |
| カバレッジ計測 | JaCoCo | 0.8.16 |
| フロントエンドのテスト | Vitest + Testing Library + MSW | 5.1.2 |
| データベース | PostgreSQL（JDBC ドライバ） | 42.7.10 |
| 画像ストレージ | Amazon S3 | - |
| インフラ | AWS（ALB + EC2 + RDS + S3） | - |

### 追加で使う予定のもの（バージョンは実装時に確定）

| 技術 | 用途 |
|------|------|
| AWS SDK for Java v2 | S3 への画像保存・署名付き URL の生成 |
| nginx | EC2 上での画面配信と `/api` のリバースプロキシ |
| Terraform / AWS CLI | インフラのコード化 |

---

## プロジェクト構成

```
RaiseTimeLine/
├── backend/          # Spring Boot アプリケーション（ポート 8080）【認証・投稿作成・タイムラインまで実装済み】
│   ├── src/main/java/com/raisetimeline/
│   │   ├── controller/   # REST コントローラー
│   │   ├── service/      # ビジネスロジック
│   │   ├── mapper/       # MyBatis Mapper インターフェース（SQL は resources/mapper/*.xml）
│   │   ├── entity/       # テーブルの 1 行を表すクラス
│   │   ├── security/     # JWT・ログイン Cookie（アクセス／リフレッシュ）・認証フィルター
│   │   ├── exception/    # 例外と共通エラー応答への変換
│   │   ├── dto/          # リクエスト/レスポンス DTO
│   │   └── config/       # Security・S3 などの設定
│   ├── src/main/resources/
│   │   ├── application.properties
│   │   └── db/migration/ # Flyway マイグレーションファイル
│   └── pom.xml
├── frontend/         # React アプリケーション（ポート 5173）【認証・投稿作成・タイムラインまで実装済み】
│   └── src/
│       ├── api/          # axios（401 時の自動リフレッシュ）と API 呼び出し
│       ├── auth/         # ログイン状態（AuthContext）
│       ├── components/   # 共通部品（レイアウト・投稿カード・投稿フォーム・タイムライン）・ルートガード
│       ├── hooks/        # 新着件数の定期確認など
│       ├── utils/        # 日時表示・文字数カウント
│       └── pages/        # 画面（S01 ログイン・S02 新規登録・S03 ホーム）
├── infra/            # Terraform【未着手】
├── .claude/          # Claude Code 用の設定・スラッシュコマンド
├── docs/             # 設計ドキュメント
│   ├── 機能一覧.md
│   ├── 機能要件.md
│   ├── 機能定義書/       # F01〜F15（機能単位）
│   ├── 画面設計.md
│   ├── DB設計.md
│   ├── API設計.md
│   ├── 技術スタック.md
│   └── インフラ構成.md
├── 要件定義書.md
└── README.md
```

---

## セットアップ

> **注意:** 現在は認証、投稿作成・編集・削除（画像 4 枚まで）、タイムライン（すべて／フォロー中・無限スクロール・新着バナー）、投稿詳細、コメント、いいね、プロフィール表示・編集（アイコン画像を含む）、フォロー、画像アップロードまで実装済みです（ユーザー検索は未実装）。バックエンドとフロントエンドを両方起動し、http://localhost:5173 で動作を確認します。

### 前提条件

- Java 25
- Maven
- Node.js（npm）
- Docker（ローカルの PostgreSQL と、テスト用の Testcontainers で使用）
- AWS CLI・Terraform（AWS へデプロイする場合）

### リポジトリのクローン

```bash
git clone https://github.com/DaikiTanaka8/RaiseTimeLine.git
cd RaiseTimeLine
```

### 環境変数（.env）の作成とローカル DB の起動

```bash
cp .env.example .env
# .env を開き、DB_PASSWORD を変更し、JWT_SECRET に次のコマンドの結果を設定する
openssl rand -base64 48

docker compose up -d   # PostgreSQL 17（ホスト側ポート 5433）と S3Mock（画像保存用の S3 互換サーバー、ポート 9090）
```

`.env` は Git にコミットしません（`.gitignore` 済み）。

### バックエンド起動

```bash
# ポート競合があれば既存プロセスを停止
lsof -ti:8080 | xargs kill -9 2>/dev/null || true

cd backend
mvn spring-boot:run
# → http://localhost:8080/api（API のみ。画面はフロントエンドから）
```

### バックエンドのテスト

```bash
cd backend
mvn test     # Testcontainers が PostgreSQL と S3Mock を起動するため Docker が必要
mvn verify   # テストに加えてカバレッジの閾値を確認する
```

テストは使い捨てのコンテナで実行し、開発用・本番の DB には書き込みません。カバレッジのレポートは `backend/target/site/jacoco/index.html` に出力されます。テストの方針・技法・機能との対応は [docs/テスト計画.md](docs/テスト計画.md) を参照してください。

PR を作る・更新するたびに、GitHub Actions（[.github/workflows/ci.yml](.github/workflows/ci.yml)）がバックエンド・フロントエンドのテストとビルドを自動で実行します。

### フロントエンド起動

```bash
# ポート競合があれば既存プロセスを停止
lsof -ti:5173 | xargs kill -9 2>/dev/null || true

cd frontend
npm install
npm run dev
# → http://localhost:5173（/api はバックエンドの 8080 へプロキシ）
```

### フロントエンドのテスト

```bash
cd frontend
npm test            # 単体テスト（API は MSW で模擬するのでバックエンド・Docker は不要）
npm run coverage    # テストに加えてカバレッジの閾値を確認する（レポートは frontend/coverage/）
```

Claude Code では `/start-backend`・`/start-frontend` のスラッシュコマンドでも起動できます（[.claude/commands/](.claude/commands/)）。

### 使用ポート

| サーバー | ポート |
|---------|--------|
| バックエンド（Spring Boot） | 8080 |
| フロントエンド（Vite） | 5173 |

---

## API 設計

ベース URL: `http://localhost:8080/api`（本番は ALB の DNS 名 + `/api`）

認証が必要な API は、ログイン時に発行される HttpOnly Cookie で認証します。一覧系はカーソル方式のページング（1 回 20 件）です。詳細は [docs/API設計.md](docs/API設計.md) を参照してください。

### 認証・ユーザー

| メソッド | パス | 説明 |
|---------|------|------|
| POST | /auth/signup | 新規登録（成功時に自動ログイン） |
| POST | /auth/login | ログイン |
| POST | /auth/refresh | アクセストークンの再発行 |
| POST | /auth/logout | ログアウト |
| GET | /auth/me | ログイン中の自分の情報 |
| GET | /users/{handle} | プロフィール取得 |
| GET | /users/{handle}/posts | そのユーザーの投稿一覧 |
| PUT | /users/me | プロフィール更新 |
| GET | /users/search | ユーザー検索（`q`・`cursor`） |

### 投稿・コメント・いいね

| メソッド | パス | 説明 |
|---------|------|------|
| GET | /posts | タイムライン（`tab=all` / `tab=following`、`cursor`） |
| POST | /posts | 投稿作成 |
| GET | /posts/{id} | 投稿詳細 |
| PUT | /posts/{id} | 投稿編集（本人のみ） |
| DELETE | /posts/{id} | 投稿削除（本人のみ） |
| GET | /posts/{id}/comments | コメント一覧 |
| POST | /posts/{id}/comments | コメント投稿 |
| PUT | /comments/{id} | コメント編集（本人のみ） |
| DELETE | /comments/{id} | コメント削除（本人のみ） |
| POST | /posts/{id}/like | いいね（冪等） |
| DELETE | /posts/{id}/like | いいね解除（冪等） |

### フォロー・画像

| メソッド | パス | 説明 |
|---------|------|------|
| POST | /users/{handle}/follow | フォロー（冪等） |
| DELETE | /users/{handle}/follow | フォロー解除（冪等） |
| GET | /users/{handle}/following | フォロー中一覧 |
| GET | /users/{handle}/followers | フォロワー一覧 |
| POST | /images | 画像アップロード（`multipart/form-data`） |

### エラー応答

| HTTP ステータス | 意味 |
|----------------|------|
| 400 | 入力値が不正 |
| 401 | 未ログイン |
| 403 | 権限なし（他人の投稿・コメントの編集・削除など） |
| 404 | 対象が存在しない |
| 409 | 重複（登録済みのメール・handle） |
| 413 / 415 | 画像のサイズ超過 / 非対応の形式 |

---

## DB 設計

テーブルは 8 つです。詳細は [docs/DB設計.md](docs/DB設計.md) を参照してください。

| テーブル | 説明 |
|---------|------|
| users | ユーザー（認証情報とプロフィール） |
| posts | 投稿 |
| post_images | 投稿に添付された画像（1 投稿につき最大 4 枚） |
| uploads | アップロードされた画像（誰がどの用途でアップロードしたか） |
| comments | 投稿へのコメント |
| likes | 投稿へのいいね（誰がどの投稿にいいねしたか） |
| follows | フォロー関係 |
| refresh_tokens | ログイン状態を延長するリフレッシュトークン（ハッシュのみ保存） |

```mermaid
erDiagram
    USERS ||--o{ POSTS : "投稿する"
    USERS ||--o{ COMMENTS : "コメントする"
    USERS ||--o{ LIKES : "いいねする"
    USERS ||--o{ FOLLOWS : "フォローする(follower)"
    USERS ||--o{ FOLLOWS : "フォローされる(followee)"
    POSTS ||--o{ POST_IMAGES : "画像を持つ"
    POSTS ||--o{ COMMENTS : "コメントを受ける"
    POSTS ||--o{ LIKES : "いいねを受ける"

    USERS {
        bigint id PK
        string email UK
        string password_hash
        string handle UK
        string display_name
        string bio
        string avatar_key
        timestamp created_at
        timestamp updated_at
    }
    POSTS {
        bigint id PK
        bigint user_id FK
        string body
        timestamp created_at
        timestamp updated_at
    }
    POST_IMAGES {
        bigint id PK
        bigint post_id FK
        string image_key
        int sort_order
        timestamp created_at
    }
    COMMENTS {
        bigint id PK
        bigint post_id FK
        bigint user_id FK
        string body
        timestamp created_at
        timestamp updated_at
    }
    LIKES {
        bigint user_id PK
        bigint post_id PK
        timestamp created_at
    }
    FOLLOWS {
        bigint follower_id PK
        bigint followee_id PK
        timestamp created_at
    }
```

### 設計のポイント

| ポイント | 内容 |
|---------|------|
| 二重いいね・二重フォローの防止 | `likes` は `(user_id, post_id)`、`follows` は `(follower_id, followee_id)` を複合主キーにし、同時リクエストでも DB が 1 件に保つ |
| 第三者の反応 | いいね・コメントの `user_id` は操作したユーザー。投稿者本人でも第三者でも同じ仕組みで記録する |
| いいね数・コメント数 | 列として持たず `COUNT` で集計する（第三者の操作でずれない） |
| 編集済みの判定 | `updated_at > created_at` で判定する |
| ユーザー検索 | `lower(handle)` の一意インデックス。`display_name` も含めた部分一致は `ILIKE` |
| インプレッション | **閲覧数の列・テーブルは作らない** |
| 画像 | ファイルは S3、DB にはキー（`image_key` / `avatar_key`）のみ保存 |
| 削除 | 物理削除。外部キーは `ON DELETE CASCADE` |

---

## 画面構成

| No. | 画面名 | パス | 説明 |
|-----|--------|------|------|
| S01 | ログイン | `/login` | メール・パスワードでログインする |
| S02 | 新規登録 | `/signup` | アカウントを登録する |
| S03 | ホーム | `/` | 投稿フォームとタイムライン（すべて／フォロー中） |
| S04 | 投稿詳細 | `/posts/:id` | 投稿とコメント一覧、コメント入力 |
| S05 | プロフィール | `/users/:handle` | ユーザー情報と投稿一覧 |
| S06 | プロフィール編集 | `/settings/profile` | 表示名・自己紹介・アイコンの編集 |
| S07 | フォロー・フォロワー一覧 | `/users/:handle/following` `/users/:handle/followers` | フォロー中／フォロワーの一覧 |
| S08 | ユーザー検索 | `/search` | ユーザーを検索してフォローする |
| S09 | エラー（404 など） | `*` | 存在しないページ・削除された投稿 |

詳細な画面設計・画面遷移図は [docs/画面設計.md](docs/画面設計.md) を参照してください。

---

## インフラ構成

AWS（東京リージョン）に、ALB + EC2 + RDS + S3 の構成で構築する予定です。詳細は [docs/インフラ構成.md](docs/インフラ構成.md) を参照してください。

```
ユーザー ──HTTP:80──▶ ALB（Public Subnet ×2AZ）
                        │
                        ▼
                  EC2（nginx → React 静的ファイル / Spring Boot :8080）
                        │                         │
                 PostgreSQL :5432            IAM ロールで接続
                        ▼                         ▼
                RDS（Private Subnet）       S3 画像バケット（非公開）
```

| 項目 | 内容 |
|------|------|
| 通信経路 | ALB → EC2 → RDS の一方向のみ許可（セキュリティグループで制限） |
| サーバー接続 | SSH は開けず、SSM Session Manager で接続（TaskManagement と同じ） |
| 画像 | S3 バケットは全公開ブロック。表示は署名付き URL |
| 未決事項 | HTTPS 化（ドメイン・ACM）、CloudFront 配信、コスト対策（使わないときは `terraform destroy`） |

---

## ドキュメント

| ドキュメント | 内容 |
|-------------|------|
| [要件定義書](要件定義書.md) | 概要・背景・差別化ポイント・スコープ・用語 |
| [機能一覧](docs/機能一覧.md) | 機能 F01〜F15 と、画面・API・テーブルの対応表 |
| [機能要件](docs/機能要件.md) | 非機能要件・ユースケース・共通業務ルール |
| [機能定義書](docs/機能定義書/) | 機能単位の詳細（[テンプレート](docs/機能定義書/_テンプレート.md)） |
| [画面設計](docs/画面設計.md) | 画面一覧・画面遷移図・各画面の表示項目 |
| [DB設計](docs/DB設計.md) | ER 図・カラム定義・制約・インデックス |
| [API設計](docs/API設計.md) | REST API エンドポイント一覧 |
| [技術スタック](docs/技術スタック.md) | 使用技術・開発ツール |
| [インフラ構成](docs/インフラ構成.md) | AWS 構成図・セキュリティグループ・未決事項 |

### 機能定義書

| 機能 | ファイル |
|------|---------|
| F01 ユーザー登録 | [F01-ユーザー登録.md](docs/機能定義書/F01-ユーザー登録.md) |
| F02 ログイン／ログアウト | [F02-ログイン・ログアウト.md](docs/機能定義書/F02-ログイン・ログアウト.md) |
| F03 プロフィール表示 | [F03-プロフィール表示.md](docs/機能定義書/F03-プロフィール表示.md) |
| F04 プロフィール編集 | [F04-プロフィール編集.md](docs/機能定義書/F04-プロフィール編集.md) |
| F05 投稿作成 | [F05-投稿作成.md](docs/機能定義書/F05-投稿作成.md) |
| F06 投稿編集・削除 | [F06-投稿編集・削除.md](docs/機能定義書/F06-投稿編集・削除.md) |
| F07 タイムライン表示 | [F07-タイムライン表示.md](docs/機能定義書/F07-タイムライン表示.md) |
| F08 投稿詳細表示 | [F08-投稿詳細表示.md](docs/機能定義書/F08-投稿詳細表示.md) |
| F09 コメント投稿 | [F09-コメント投稿.md](docs/機能定義書/F09-コメント投稿.md) |
| F10 コメント編集・削除 | [F10-コメント編集・削除.md](docs/機能定義書/F10-コメント編集・削除.md) |
| F11 いいね／解除 | [F11-いいね.md](docs/機能定義書/F11-いいね.md) |
| F12 画像アップロード | [F12-画像アップロード.md](docs/機能定義書/F12-画像アップロード.md) |
| F13 フォロー／解除 | [F13-フォロー.md](docs/機能定義書/F13-フォロー.md) |
| F14 フォロー・フォロワー一覧 | [F14-フォロー・フォロワー一覧.md](docs/機能定義書/F14-フォロー・フォロワー一覧.md) |
| F15 ユーザー検索 | [F15-ユーザー検索.md](docs/機能定義書/F15-ユーザー検索.md) |

### ID 体系

| 接頭辞 | 意味 | 例 |
|--------|------|----|
| F | 機能 | F11 いいね |
| S | 画面 | S03 ホーム |
| UC | ユースケース | UC12 いいねする／外す |
| R | 業務ルール | R04 いいねは 1 ユーザー 1 投稿につき 1 回 |

---

## スコープ外

以下は今回の対象外です（将来の拡張として検討）。

- リポスト・引用、インプレッション数の計測と表示（**差別化ポイントとして永続的に作らない**）
- パスワードリセット・メール認証、OAuth（Google 等）ログイン
- 管理者機能・通報機能
- 通知機能
- コメントへのいいね・返信
- ダイレクトメッセージ
- 投稿・ハッシュタグの検索
- 退会（アカウント削除）
- スマートフォン向けの最適化

---

## 作者

[DaikiTanaka8](https://github.com/DaikiTanaka8)
