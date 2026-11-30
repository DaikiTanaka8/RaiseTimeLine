# DB設計

## 1. テーブル一覧

| テーブル名 | 説明 |
|-----------|------|
| users | ユーザー（認証情報とプロフィール） |
| posts | 投稿 |
| post_images | 投稿に添付された画像（1 投稿につき最大 4 枚） |
| uploads | アップロードされた画像（誰がどの用途でアップロードしたか） |
| comments | 投稿へのコメント |
| likes | 投稿へのいいね（誰がどの投稿にいいねしたか） |
| follows | フォロー関係（誰が誰をフォローしているか） |
| refresh_tokens | ログイン状態を延長するリフレッシュトークン（ハッシュのみ保存） |

> **インプレッション（閲覧数）を保持するテーブル・列は意図的に作らない。**
> リポストも作らないため、`posts` に「元投稿 ID」の列もない。

---

## 2. ER図

```mermaid
erDiagram
    USERS ||--o{ POSTS : "投稿する"
    USERS ||--o{ COMMENTS : "コメントする"
    USERS ||--o{ LIKES : "いいねする"
    USERS ||--o{ FOLLOWS : "フォローする(follower)"
    USERS ||--o{ FOLLOWS : "フォローされる(followee)"
    USERS ||--o{ REFRESH_TOKENS : "ログインを保持する"
    USERS ||--o{ UPLOADS : "画像をアップロードする"
    UPLOADS ||--o| POST_IMAGES : "投稿画像に使われる"
    UPLOADS ||--o| USERS : "アイコンに使われる"
    POSTS ||--o{ POST_IMAGES : "画像を持つ"
    POSTS ||--o{ COMMENTS : "コメントを受ける"
    POSTS ||--o{ LIKES : "いいねを受ける"

    USERS {
        bigint id PK "主キー（自動採番）"
        string email UK "メールアドレス（小文字で保存）"
        string password_hash "BCrypt ハッシュ"
        string handle UK "@ID（大文字小文字を区別せず一意）"
        string display_name "表示名"
        string bio "自己紹介（任意）"
        string avatar_key "アイコン画像の S3 キー（任意）"
        timestamp created_at "作成日時"
        timestamp updated_at "更新日時"
    }

    POSTS {
        bigint id PK "主キー（自動採番）"
        bigint user_id FK "投稿者"
        string body "本文（画像のみの場合は空文字）"
        timestamp created_at "作成日時"
        timestamp updated_at "更新日時（作成時と異なれば編集済み）"
    }

    POST_IMAGES {
        bigint id PK "主キー（自動採番）"
        bigint post_id FK "投稿"
        string image_key UK "S3 のオブジェクトキー"
        int sort_order "表示順（0〜3）"
        timestamp created_at "作成日時"
    }

    UPLOADS {
        string image_key PK "S3 のオブジェクトキー"
        bigint user_id FK "アップロードしたユーザー"
        string purpose "用途（post / avatar）"
        timestamp created_at "アップロード日時"
    }

    COMMENTS {
        bigint id PK "主キー（自動採番）"
        bigint post_id FK "コメント先の投稿"
        bigint user_id FK "コメントしたユーザー"
        string body "本文"
        timestamp created_at "作成日時"
        timestamp updated_at "更新日時"
    }

    LIKES {
        bigint user_id PK, FK "いいねしたユーザー"
        bigint post_id PK, FK "いいねされた投稿"
        timestamp created_at "いいね日時"
    }

    FOLLOWS {
        bigint follower_id PK, FK "フォローする側"
        bigint followee_id PK, FK "フォローされる側"
        timestamp created_at "フォロー日時"
    }

    REFRESH_TOKENS {
        bigint id PK "主キー（自動採番）"
        bigint user_id FK "トークンの持ち主"
        string token_hash UK "トークンの SHA-256（16 進）"
        timestamp expires_at "有効期限"
        timestamp created_at "発行日時"
    }
```

---

## 3. カラム定義

共通方針: 主キーは `BIGINT`（`GENERATED ALWAYS AS IDENTITY`）、日時は `TIMESTAMP`（UTC で保存）、文字列は `VARCHAR`。

### users テーブル

| カラム名 | 型 | 必須 | 説明 |
|---------|-----|------|------|
| id | BIGINT | ○ | 主キー |
| email | VARCHAR(254) | ○ | メールアドレス。小文字に正規化して保存。UNIQUE |
| password_hash | VARCHAR(100) | ○ | BCrypt ハッシュ（60 文字程度） |
| handle | VARCHAR(15) | ○ | `@` に続く ID。3〜15 文字、英数字と `_`。登録後は変更不可 |
| display_name | VARCHAR(30) | ○ | 表示名（1〜30 文字） |
| bio | VARCHAR(160) | - | 自己紹介。未設定は NULL |
| avatar_key | VARCHAR(255) | - | アイコンの S3 キー。未設定は NULL（既定アイコンを表示）。`uploads.image_key` への FK |
| created_at | TIMESTAMP | ○ | 作成日時 |
| updated_at | TIMESTAMP | ○ | 更新日時 |

### posts テーブル

| カラム名 | 型 | 必須 | 説明 |
|---------|-----|------|------|
| id | BIGINT | ○ | 主キー |
| user_id | BIGINT | ○ | 投稿者。`users.id` への FK |
| body | VARCHAR(280) | ○ | 本文。画像のみ投稿の場合は空文字。CHECK で 280 文字以内 |
| created_at | TIMESTAMP | ○ | 作成日時 |
| updated_at | TIMESTAMP | ○ | 更新日時。`updated_at > created_at` なら「編集済み」 |

### post_images テーブル

| カラム名 | 型 | 必須 | 説明 |
|---------|-----|------|------|
| id | BIGINT | ○ | 主キー |
| post_id | BIGINT | ○ | `posts.id` への FK |
| image_key | VARCHAR(255) | ○ | S3 オブジェクトキー（例: `posts/2026/11/{uuid}.jpg`）。UNIQUE（同じ画像を 2 つの投稿に使えない）。`uploads.image_key` への FK |
| sort_order | SMALLINT | ○ | 表示順。0〜3。CHECK で範囲を制限 |
| created_at | TIMESTAMP | ○ | 作成日時 |

### uploads テーブル

`POST /images` でアップロードした画像を、アップロードした本人と用途とともに記録する。投稿・アイコンに紐づけるときに「自分がアップロードした、その用途の画像か」を確認するために使う（F12）。

| カラム名 | 型 | 必須 | 説明 |
|---------|-----|------|------|
| image_key | VARCHAR(255) | ○ | 主キー。S3 オブジェクトキー |
| user_id | BIGINT | ○ | アップロードしたユーザー。`users.id` への FK |
| purpose | VARCHAR(10) | ○ | `post`（投稿画像）または `avatar`（アイコン）。CHECK で制限 |
| created_at | TIMESTAMP | ○ | アップロード日時 |

行は S3 上のファイルと 1 対 1 で、S3 から削除するときに行も削除する。どこにも紐づかなかった画像（孤児画像）は、毎日 UTC 4 時 30 分の定期処理で、アップロードから 24 時間以上経ち `post_images` にも `users.avatar_key` にも使われていないものを S3 と DB から削除する。

### comments テーブル

| カラム名 | 型 | 必須 | 説明 |
|---------|-----|------|------|
| id | BIGINT | ○ | 主キー |
| post_id | BIGINT | ○ | コメント先。`posts.id` への FK |
| user_id | BIGINT | ○ | コメントしたユーザー。`users.id` への FK（投稿者本人でも第三者でもよい） |
| body | VARCHAR(140) | ○ | 本文（1〜140 文字） |
| created_at | TIMESTAMP | ○ | 作成日時 |
| updated_at | TIMESTAMP | ○ | 更新日時 |

### likes テーブル

| カラム名 | 型 | 必須 | 説明 |
|---------|-----|------|------|
| user_id | BIGINT | ○ | いいねしたユーザー。`users.id` への FK |
| post_id | BIGINT | ○ | いいねされた投稿。`posts.id` への FK |
| created_at | TIMESTAMP | ○ | いいね日時 |

主キーは `(user_id, post_id)` の複合キー。**これにより「1 ユーザー 1 投稿 1 回」をデータベースが保証する**（同時リクエストでも二重登録されない）。

### follows テーブル

| カラム名 | 型 | 必須 | 説明 |
|---------|-----|------|------|
| follower_id | BIGINT | ○ | フォローする側。`users.id` への FK |
| followee_id | BIGINT | ○ | フォローされる側。`users.id` への FK |
| created_at | TIMESTAMP | ○ | フォロー日時 |

主キーは `(follower_id, followee_id)`。`CHECK (follower_id <> followee_id)` で自己フォローを禁止する。

### refresh_tokens テーブル

| カラム名 | 型 | 必須 | 説明 |
|---------|-----|------|------|
| id | BIGINT | ○ | 主キー |
| user_id | BIGINT | ○ | FK → users.id |
| token_hash | CHAR(64) | ○ | リフレッシュトークンの SHA-256（16 進）。生の値は保存しない。UNIQUE |
| expires_at | TIMESTAMP | ○ | 有効期限（発行から 7 日） |
| created_at | TIMESTAMP | ○ | 発行日時 |

使うたびに行を削除して新しい行を作る（ローテーション）。ログアウトで行を削除する。期限切れの行は、毎日 UTC 4 時の定期処理（`@Scheduled`）でまとめて削除する。

---

## 4. 制約・インデックス

| テーブル | 種別 | 内容 | 目的 |
|---------|------|------|------|
| users | UNIQUE | `email` | メール重複防止 |
| users | UNIQUE INDEX | `lower(handle)` | handle の大文字小文字を区別しない一意性。ユーザー検索の完全一致にも利用 |
| posts | INDEX | `(created_at DESC, id DESC)` | 「すべて」タイムライン |
| posts | INDEX | `(user_id, created_at DESC, id DESC)` | プロフィールの投稿一覧、「フォロー中」タイムライン |
| post_images | UNIQUE | `(post_id, sort_order)` | 表示順の重複防止。投稿ごとの画像の取得 |
| post_images | UNIQUE | `image_key` | 同じ画像の使い回し防止。孤児画像の判定 |
| uploads | INDEX | `(created_at)` | 孤児画像の掃除で古いものを探す |
| comments | INDEX | `(post_id, created_at, id)` | 投稿詳細のコメント一覧、コメント数の集計 |
| likes | PK | `(user_id, post_id)` | 二重いいね防止、「自分がいいね済みか」の判定 |
| likes | INDEX | `(post_id)` | いいね数の集計 |
| follows | PK | `(follower_id, followee_id)` | 二重フォロー防止、「フォロー中」一覧 |
| follows | INDEX | `(followee_id)` | フォロワー一覧・フォロワー数 |
| refresh_tokens | UNIQUE | `token_hash` | トークンからの検索・重複防止 |
| refresh_tokens | INDEX | `(user_id)` | ユーザー削除時のカスケード削除 |

### 外部キーの削除時の動作

`post_images.image_key`・`users.avatar_key` → `uploads.image_key` 以外はすべて `ON DELETE CASCADE`。この 2 つは削除時の動作を指定しない（使われている画像の `uploads` の行は削除できない。孤児画像の掃除で使用中の画像を消さないための保証）。投稿を削除すると、その `post_images`・`comments`・`likes` も同時に削除される（業務ルール R09）。
S3 上の画像ファイルは DB のカスケードでは消えないため、アプリ側で削除する（R15）。

---

## 5. 設計判断メモ

| 項目 | 判断 | 理由・将来の見直し |
|------|------|-------------------|
| いいね数・コメント数 | `COUNT` で集計して返す（列として持たない） | 整合性を優先し、第三者の操作で数字がずれない。性能問題が出たら `posts.like_count` 等への非正規化を検討 |
| 画像の保持方法 | ファイルは S3、DB にはキーのみ | DB を肥大化させない。表示 URL は API が署名付き URL に変換 |
| 画像のテーブル分離 | `post_images` を別テーブルにした | 1 投稿に複数枚。枚数上限の変更が容易 |
| アップロードの記録 | `uploads` に「誰が・何の用途で」アップロードしたかを記録 | 他人の画像キーを投稿・アイコンに使えないようにする。紐づかなかった画像を DB だけで見つけて掃除できる（S3 のライフサイクルルールや `tmp/` からの移動が不要） |
| 削除方式 | 物理削除（論理削除なし） | 学習用に単純化。削除した投稿は復元できない |
| ユーザー検索 | `ILIKE '%q%'`。インデックスは `lower(handle)` のみ | 受講生規模では全件走査でも十分。件数が増えたら `pg_trgm` の GIN インデックスを追加 |
| 閲覧数 | 列・テーブルを作らない | 差別化ポイント（インプレッション非表示）。後から安易に追加しない |
| マイグレーション | Flyway（`db/migration/V1__create_users_table.sql` …）。テーブルは機能を実装するときに V2, V3… で追加する | TaskManagement と同様。適用済みのファイルは書き換えない |
| リフレッシュトークン | DB に SHA-256 ハッシュのみ保存し、使うたびに削除して作り直す | DB が漏れても生のトークンは分からない。ログアウトで確実に失効させられる。使用済みトークンの再利用検知（全トークン失効）は今回は行わない |
| DB アクセス | MyBatis（SQL は XML マッパーに書く） | 集計・カーソルページングなどの SQL を明示的に書くため。JPA は使わない |
