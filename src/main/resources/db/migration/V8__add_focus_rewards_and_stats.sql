-- 专注奖励 outbox、每日专注汇总、连续天数，以及积分流水事件幂等字段。
CREATE TABLE focus_outbox
(
    event_id            CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '事件 ID（UUID v4）',
    user_id             CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '归属用户 ID（users.id）',
    session_id          CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '专注会话 ID',
    task_id             CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '任务 ID，自由专注为空',
    delta_seconds       INT                                              NOT NULL COMMENT '本次结算新增秒数',
    accumulated_seconds INT                                              NOT NULL COMMENT '结算后会话累计秒数',
    cause               VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'heartbeat/pause/complete/terminate/start_replaced/task_deleted',
    settled_at          DATETIME(3)                                      NOT NULL COMMENT '结算时间（UTC）',
    status              VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'pending' COMMENT 'pending/sent',
    attempts            INT                                              NOT NULL DEFAULT 0 COMMENT '发送尝试次数',
    created_at          DATETIME(3)                                      NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '写入时间（UTC）',
    sent_at             DATETIME(3)                                      NULL COMMENT 'Kafka 确认后的发送时间（UTC）',
    PRIMARY KEY (event_id),
    KEY idx_focus_outbox_status_created (status, created_at),
    CONSTRAINT fk_focus_outbox_user_id FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_focus_outbox_delta CHECK (delta_seconds > 0),
    CONSTRAINT ck_focus_outbox_accumulated CHECK (accumulated_seconds >= 0),
    CONSTRAINT ck_focus_outbox_cause CHECK (cause IN
        ('heartbeat', 'pause', 'complete', 'terminate', 'start_replaced', 'task_deleted')),
    CONSTRAINT ck_focus_outbox_status CHECK (status IN ('pending', 'sent')),
    CONSTRAINT ck_focus_outbox_attempts CHECK (attempts >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '专注奖励事件事务性 outbox';

ALTER TABLE point_transactions
    ADD COLUMN source_event_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL
        COMMENT '专注奖励事件 ID；focus_reward 必填' AFTER reference_id,
    ADD UNIQUE KEY uk_point_transactions_source_event (source_event_id),
    ADD CONSTRAINT ck_point_transactions_source_event CHECK (
        (reason = 'focus_reward' AND source_event_id IS NOT NULL)
            OR (reason <> 'focus_reward' AND source_event_id IS NULL)
        );

CREATE TABLE user_focus_daily
(
    user_id         CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '用户 ID（users.id）',
    focus_date      DATE                                             NOT NULL COMMENT 'Asia/Shanghai 自然日',
    focus_seconds   BIGINT                                           NOT NULL DEFAULT 0 COMMENT '当日累计专注秒数',
    qualified       BOOLEAN                                          NOT NULL DEFAULT FALSE COMMENT '是否达到 120 秒',
    qualified_at    DATETIME(3)                                      NULL COMMENT '首次达标时间（UTC）',
    updated_at      DATETIME(3)                                      NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (user_id, focus_date),
    CONSTRAINT fk_user_focus_daily_user_id FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_user_focus_daily_seconds CHECK (focus_seconds >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '用户每日专注汇总';

CREATE TABLE user_focus_streaks
(
    user_id             CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '用户 ID（users.id）',
    current_streak_days INT                                              NOT NULL DEFAULT 0 COMMENT '当前连续达标天数',
    last_qualified_date DATE                                             NULL COMMENT '最近一次达标日期',
    updated_at          DATETIME(3)                                      NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (user_id),
    CONSTRAINT fk_user_focus_streaks_user_id FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_user_focus_streaks_days CHECK (current_streak_days >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '用户连续专注天数';

CREATE INDEX idx_focus_sessions_user_started
    ON focus_sessions (user_id, started_at);
