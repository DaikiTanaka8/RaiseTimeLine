-- 投稿（F05・F07）. 本文は 280 文字以内（R01）. 画像のみの投稿は本文を空文字で保存する（R02）
-- 閲覧数・インプレッションの列、リポスト元の列は差別化ポイントにより作らない
CREATE TABLE posts (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    body       VARCHAR(280) NOT NULL,
    created_at TIMESTAMP    NOT NULL DEFAULT (CURRENT_TIMESTAMP AT TIME ZONE 'UTC'),
    updated_at TIMESTAMP    NOT NULL DEFAULT (CURRENT_TIMESTAMP AT TIME ZONE 'UTC'),
    CONSTRAINT ck_posts_body_length CHECK (char_length(body) <= 280)
);

-- 「すべて」タイムライン（created_at 降順、同時刻は id 降順. R10）
CREATE INDEX idx_posts_created_at_id ON posts (created_at DESC, id DESC);

-- プロフィールの投稿一覧、「フォロー中」タイムライン
CREATE INDEX idx_posts_user_id_created_at_id ON posts (user_id, created_at DESC, id DESC);
