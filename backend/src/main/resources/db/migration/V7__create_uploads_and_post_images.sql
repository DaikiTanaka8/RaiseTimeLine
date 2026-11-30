-- 画像アップロード（F12）. POST /images でアップロードした画像を、アップロードした本人と用途とともに記録する
-- 投稿・アイコンに紐づけるときに「自分が、その用途でアップロードした画像か」を確認する
-- どこにも紐づかないまま 24 時間経った画像は定期処理で S3 とこの表から削除する
CREATE TABLE uploads (
    image_key  VARCHAR(255) PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    purpose    VARCHAR(10)  NOT NULL CHECK (purpose IN ('post', 'avatar')),
    created_at TIMESTAMP    NOT NULL DEFAULT (CURRENT_TIMESTAMP AT TIME ZONE 'UTC')
);

-- 孤児画像の掃除で古いものを探す
CREATE INDEX idx_uploads_created_at ON uploads (created_at);

-- 投稿の添付画像（F05. 1 投稿につき最大 4 枚. R02）. 投稿を削除すると一緒に削除される（R09）
-- image_key の UNIQUE で、同じ画像を 2 つの投稿に使えないようにする
-- uploads への FK で、記録のない画像を紐づけられず、使われている画像の記録を消せないようにする（孤児画像の掃除の安全装置）
CREATE TABLE post_images (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    post_id    BIGINT       NOT NULL REFERENCES posts (id) ON DELETE CASCADE,
    image_key  VARCHAR(255) NOT NULL UNIQUE REFERENCES uploads (image_key),
    sort_order SMALLINT     NOT NULL CHECK (sort_order BETWEEN 0 AND 3),
    created_at TIMESTAMP    NOT NULL DEFAULT (CURRENT_TIMESTAMP AT TIME ZONE 'UTC'),
    CONSTRAINT uq_post_images_post_id_sort_order UNIQUE (post_id, sort_order)
);

-- アイコン（F04）も同じく uploads の記録がある画像だけを使えるようにする. 既存の avatar_key はすべて NULL
ALTER TABLE users
    ADD CONSTRAINT fk_users_avatar_key FOREIGN KEY (avatar_key) REFERENCES uploads (image_key);
