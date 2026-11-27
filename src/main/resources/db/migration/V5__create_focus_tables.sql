-- 专注模式：会话与当前活跃会话指针。
-- task_id 逻辑引用 tasks.id，不建外键，任务删除后会话历史仍保留。
-- 活跃指针只指向 running/paused 会话，由应用层维护。
CREATE TABLE focus_sessions
(
    id                 CHAR(36) CHARACTER SET ascii COLLATE ascii_bin    NOT NULL COMMENT '会话 ID（UUID v4）',
    user_id            CHAR(36) CHARACTER SET ascii COLLATE ascii_bin    NOT NULL COMMENT '归属用户 ID（users.id）',
    task_id            CHAR(36) CHARACTER SET ascii COLLATE ascii_bin    NULL COMMENT '任务 ID（tasks.id），自由专注为空',
    status             VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'running/paused/completed/terminated/timeout',
    planned_seconds    INT                                               NOT NULL COMMENT '计划秒数',
    accumulated_seconds INT                                              NOT NULL DEFAULT 0 COMMENT '已结算秒数',
    started_at         DATETIME(3)                                       NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '开始时间（UTC）',
    last_resume_at     DATETIME(3)                                       NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '当前运行段结算起点（UTC）',
    last_heartbeat_at  DATETIME(3)                                       NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '最近心跳/结算时间（UTC）',
    pause_started_at   DATETIME(3)                                       NULL COMMENT '暂停开始时间（UTC）',
    ended_at           DATETIME(3)                                       NULL COMMENT '进入终态时间（UTC）',
    end_reason         VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT 'normal/user_terminated/new_session/task_deleted/heartbeat_timeout',
    PRIMARY KEY (id),
    KEY idx_focus_sessions_user_status (user_id, status),
    KEY idx_focus_sessions_status_heartbeat (status, last_heartbeat_at),
    KEY idx_focus_sessions_task_id (task_id),
    CONSTRAINT fk_focus_sessions_user_id FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_focus_sessions_status CHECK (status IN ('running', 'paused', 'completed', 'terminated', 'timeout')),
    CONSTRAINT ck_focus_sessions_end_reason CHECK (end_reason IS NULL OR end_reason IN
        ('normal', 'user_terminated', 'new_session', 'task_deleted', 'heartbeat_timeout')),
    CONSTRAINT ck_focus_sessions_planned CHECK (planned_seconds > 0),
    CONSTRAINT ck_focus_sessions_accumulated CHECK (accumulated_seconds >= 0 AND accumulated_seconds <= planned_seconds),
    CONSTRAINT ck_focus_sessions_active_end CHECK (
        (status IN ('running', 'paused') AND ended_at IS NULL AND end_reason IS NULL)
            OR (status IN ('completed', 'terminated', 'timeout') AND ended_at IS NOT NULL AND end_reason IS NOT NULL)
        ),
    CONSTRAINT ck_focus_sessions_pause CHECK (
        (status = 'paused' AND pause_started_at IS NOT NULL)
            OR (status <> 'paused' AND pause_started_at IS NULL)
        )
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '专注会话';

CREATE TABLE user_active_focus
(
    user_id    CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '用户 ID（users.id），主键保证一人最多一个活跃会话',
    session_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '当前活跃会话 ID（focus_sessions.id）',
    updated_at DATETIME(3)                                     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '指针更新时间（UTC）',
    PRIMARY KEY (user_id),
    UNIQUE KEY uk_user_active_focus_session (session_id),
    CONSTRAINT fk_user_active_focus_user_id FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_user_active_focus_session_id FOREIGN KEY (session_id) REFERENCES focus_sessions (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '用户当前活跃专注会话指针';
