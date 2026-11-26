-- 任务模块：单日任务实例，归属用户由访问令牌确定。
-- user_id 外键指向 users.id；用户本期不可删除，禁止级联删除任务。
CREATE TABLE tasks
(
    id               CHAR(36) CHARACTER SET ascii COLLATE ascii_bin       NOT NULL COMMENT '任务 ID（UUID v4）',
    user_id          CHAR(36) CHARACTER SET ascii COLLATE ascii_bin       NOT NULL COMMENT '归属用户 ID（users.id）',
    title            VARCHAR(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '任务标题',
    duration_minutes INT                                                  NOT NULL COMMENT '计划专注时长（分钟）',
    time_type        VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin    NOT NULL COMMENT '时间段：anytime/morning/afternoon/evening',
    task_date        DATE                                                 NOT NULL COMMENT '归属日历日（YYYY-MM-DD）',
    emoji            VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL COMMENT '任务图标 emoji',
    icon_tone        VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin    NOT NULL DEFAULT 'neutral' COMMENT '图标背景枚举',
    notes            VARCHAR(2000) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL COMMENT '备注',
    completed        TINYINT(1)                                           NOT NULL DEFAULT 0 COMMENT '是否完成，由专注模块维护',
    focused_seconds  BIGINT                                               NOT NULL DEFAULT 0 COMMENT '累计专注秒数，由专注模块维护',
    created_at       DATETIME(3)                                          NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    updated_at       DATETIME(3)                                          NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tasks_user_date_created (user_id, task_date, created_at, id),
    CONSTRAINT fk_tasks_user_id FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_tasks_title_length CHECK (CHAR_LENGTH(title) BETWEEN 1 AND 200),
    CONSTRAINT ck_tasks_duration CHECK (duration_minutes BETWEEN 1 AND 5999),
    CONSTRAINT ck_tasks_time_type CHECK (time_type IN ('anytime', 'morning', 'afternoon', 'evening')),
    CONSTRAINT ck_tasks_emoji_length CHECK (emoji IS NULL OR CHAR_LENGTH(emoji) BETWEEN 1 AND 32),
    CONSTRAINT ck_tasks_icon_tone CHECK (icon_tone IN ('morning', 'afternoon', 'evening', 'anytime', 'neutral')),
    CONSTRAINT ck_tasks_notes_length CHECK (notes IS NULL OR CHAR_LENGTH(notes) <= 2000),
    CONSTRAINT ck_tasks_focused_seconds CHECK (focused_seconds >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '任务表';
