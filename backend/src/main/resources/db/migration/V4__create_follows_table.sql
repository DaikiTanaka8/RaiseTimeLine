-- フォロー関係（F13）. 「フォロー中」タイムライン（F07）の絞り込みに使うため先に作る
-- 複合主キーで二重フォローを防ぎ、CHECK で自己フォローを禁止する（R06）
CREATE TABLE follows (
    follower_id BIGINT    NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    followee_id BIGINT    NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at  TIMESTAMP NOT NULL DEFAULT (CURRENT_TIMESTAMP AT TIME ZONE 'UTC'),
    PRIMARY KEY (follower_id, followee_id),
    CONSTRAINT ck_follows_not_self CHECK (follower_id <> followee_id)
);

-- フォロワー一覧・フォロワー数
CREATE INDEX idx_follows_followee_id ON follows (followee_id);
