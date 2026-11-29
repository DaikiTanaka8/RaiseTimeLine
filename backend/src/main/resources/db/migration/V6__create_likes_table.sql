-- いいね（F11）. 複合主キーで「1 ユーザー 1 投稿 1 回」を DB が保証する（R04. 同時リクエストでも二重にならない）
-- 投稿を削除するといいねも削除される（R09）
CREATE TABLE likes (
    user_id    BIGINT    NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    post_id    BIGINT    NOT NULL REFERENCES posts (id) ON DELETE CASCADE,
    created_at TIMESTAMP NOT NULL DEFAULT (CURRENT_TIMESTAMP AT TIME ZONE 'UTC'),
    PRIMARY KEY (user_id, post_id)
);

-- いいね数の集計
CREATE INDEX idx_likes_post_id ON likes (post_id);
