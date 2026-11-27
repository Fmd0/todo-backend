-- 排行榜聚合：按 started_at 范围筛选并按 user_id 分组汇总。
CREATE INDEX idx_focus_sessions_started_user
    ON focus_sessions (started_at, user_id);
