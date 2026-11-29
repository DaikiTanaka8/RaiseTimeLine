-- リフレッシュトークン（F02）. 生の値は保存せず SHA-256 ハッシュだけを持つ
-- 使うたびに行を削除して作り直す（ローテーション）. ログアウトで行を削除する
CREATE TABLE refresh_tokens (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT    NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash CHAR(64)  NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT (CURRENT_TIMESTAMP AT TIME ZONE 'UTC'),
    CONSTRAINT uq_refresh_tokens_token_hash UNIQUE (token_hash)
);

-- ユーザーごとの期限切れトークンの削除に使う
CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
