-- 用户模块唯一一张表：users
-- 说明：id 使用 UUID v4 字符串；username 使用 utf8mb4_bin 保证区分大小写；不建软删除字段。
CREATE TABLE users
(
    id            CHAR(36) CHARACTER SET ascii COLLATE ascii_bin   NOT NULL COMMENT '用户 ID（UUID v4）',
    username      VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '登录用户名，区分大小写',
    password_hash VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'BCrypt 密码哈希',
    nickname      VARCHAR(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT '小章鱼' COMMENT '展示昵称，允许重复',
    avatar_id     VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'octopus' COMMENT '预置头像 ID',
    created_at    DATETIME(3)                                      NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    updated_at    DATETIME(3)                                      NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_users_username (username),
    CONSTRAINT ck_users_username_length CHECK (CHAR_LENGTH(username) BETWEEN 2 AND 32),
    CONSTRAINT ck_users_nickname_length CHECK (CHAR_LENGTH(nickname) BETWEEN 1 AND 16),
    CONSTRAINT ck_users_password_hash CHECK (password_hash <> ''),
    CONSTRAINT ck_users_avatar_id CHECK (avatar_id IN ('octopus', 'fox', 'whale', 'cat', 'rabbit', 'sunflower', 'penguin', 'moon'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '用户账号表';
