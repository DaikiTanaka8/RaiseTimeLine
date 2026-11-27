-- ユーザー（認証情報とプロフィール）
-- 閲覧数・インプレッションの列は差別化ポイントにより作らない
CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    handle        VARCHAR(15)  NOT NULL,
    display_name  VARCHAR(30)  NOT NULL,
    bio           VARCHAR(160),
    avatar_key    VARCHAR(255),
    created_at    TIMESTAMP    NOT NULL DEFAULT (CURRENT_TIMESTAMP AT TIME ZONE 'UTC'),
    updated_at    TIMESTAMP    NOT NULL DEFAULT (CURRENT_TIMESTAMP AT TIME ZONE 'UTC'),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_email_lower CHECK (email = lower(email)),
    CONSTRAINT ck_users_handle_format CHECK (handle ~ '^[A-Za-z0-9_]{3,15}$')
);

-- handle は大文字小文字を区別せず一意（R12）
CREATE UNIQUE INDEX uq_users_handle_lower ON users (lower(handle));
