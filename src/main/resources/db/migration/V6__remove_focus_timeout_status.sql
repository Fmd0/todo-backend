-- 专注模式修正：移除 timeout 终态，超时扫描改为自动 paused。
-- 旧版本 timeout 记录转为 paused；旧扫描曾删除指针，这里只为每个用户最近一条
-- timeout 记录补一个指针（不覆盖已有活跃指针），避免迁移后出现无指针的活跃会话。
ALTER TABLE focus_sessions
    DROP CHECK ck_focus_sessions_status,
    DROP CHECK ck_focus_sessions_end_reason,
    DROP CHECK ck_focus_sessions_active_end;

INSERT INTO user_active_focus (user_id, session_id, updated_at)
SELECT legacy.user_id, legacy.id, UTC_TIMESTAMP(3)
FROM (
         SELECT user_id,
                id,
                ROW_NUMBER() OVER (PARTITION BY user_id ORDER BY ended_at DESC, id DESC) AS rn
         FROM focus_sessions
         WHERE status = 'timeout'
     ) legacy
WHERE legacy.rn = 1
  AND NOT EXISTS (
    SELECT 1
    FROM user_active_focus active
    WHERE active.user_id = legacy.user_id
);

UPDATE focus_sessions
SET status           = 'paused',
    pause_started_at = COALESCE(ended_at, pause_started_at, last_heartbeat_at, UTC_TIMESTAMP(3)),
    ended_at         = NULL,
    end_reason       = NULL
WHERE status = 'timeout';

ALTER TABLE focus_sessions
    MODIFY COLUMN status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL
        COMMENT 'running/paused/completed/terminated',
    MODIFY COLUMN end_reason VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL
        COMMENT 'normal/user_terminated/new_session/task_deleted',
    ADD CONSTRAINT ck_focus_sessions_status
        CHECK (status IN ('running', 'paused', 'completed', 'terminated')),
    ADD CONSTRAINT ck_focus_sessions_end_reason
        CHECK (end_reason IS NULL OR end_reason IN
            ('normal', 'user_terminated', 'new_session', 'task_deleted')),
    ADD CONSTRAINT ck_focus_sessions_active_end
        CHECK (
            (status IN ('running', 'paused') AND ended_at IS NULL AND end_reason IS NULL)
                OR (status IN ('completed', 'terminated') AND ended_at IS NOT NULL AND end_reason IS NOT NULL)
            );
