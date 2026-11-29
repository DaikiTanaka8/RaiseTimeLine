-- コメント（F09・F10）. 本文は 1〜140 文字（R03）. 1 階層のみで、返信・いいねの列は持たない（R05）
-- 投稿を削除するとコメントも削除される（R09）
CREATE TABLE comments (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    post_id    BIGINT       NOT NULL REFERENCES posts (id) ON DELETE CASCADE,
    user_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    body       VARCHAR(140) NOT NULL,
    created_at TIMESTAMP    NOT NULL DEFAULT (CURRENT_TIMESTAMP AT TIME ZONE 'UTC'),
    updated_at TIMESTAMP    NOT NULL DEFAULT (CURRENT_TIMESTAMP AT TIME ZONE 'UTC'),
    CONSTRAINT ck_comments_body_length CHECK (char_length(body) BETWEEN 1 AND 140)
);

-- 投稿詳細のコメント一覧（古い順）、コメント数の集計
CREATE INDEX idx_comments_post_id_created_at_id ON comments (post_id, created_at, id);
