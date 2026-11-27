package org.example.todobackend.module.focus.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 专注会话实体。终态会话保留用于历史与审计。
 */
@Getter
@Setter
@TableName("focus_sessions")
public class FocusSession {

    public static final String STATUS_RUNNING = "running";
    public static final String STATUS_PAUSED = "paused";
    public static final String STATUS_COMPLETED = "completed";
    public static final String STATUS_TERMINATED = "terminated";
    public static final String STATUS_TIMEOUT = "timeout";

    public static final String REASON_NORMAL = "normal";
    public static final String REASON_USER_TERMINATED = "user_terminated";
    public static final String REASON_NEW_SESSION = "new_session";
    public static final String REASON_TASK_DELETED = "task_deleted";
    public static final String REASON_HEARTBEAT_TIMEOUT = "heartbeat_timeout";

    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    @TableField("user_id")
    private String userId;

    @TableField("task_id")
    private String taskId;

    private String status;

    @TableField("planned_seconds")
    private int plannedSeconds;

    @TableField("accumulated_seconds")
    private int accumulatedSeconds;

    @TableField("started_at")
    private LocalDateTime startedAt;

    @TableField("last_resume_at")
    private LocalDateTime lastResumeAt;

    @TableField("last_heartbeat_at")
    private LocalDateTime lastHeartbeatAt;

    @TableField("pause_started_at")
    private LocalDateTime pauseStartedAt;

    @TableField("ended_at")
    private LocalDateTime endedAt;

    @TableField("end_reason")
    private String endReason;
}
