package org.example.todobackend.module.focus.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 专注奖励事件 outbox 行。
 */
@Getter
@Setter
@TableName("focus_outbox")
public class FocusOutbox {

    public static final String STATUS_PENDING = "pending";

    public static final String STATUS_SENT = "sent";

    @TableId(value = "event_id", type = IdType.INPUT)
    private String eventId;

    @TableField("user_id")
    private String userId;

    @TableField("session_id")
    private String sessionId;

    @TableField("task_id")
    private String taskId;

    @TableField("delta_seconds")
    private int deltaSeconds;

    @TableField("accumulated_seconds")
    private int accumulatedSeconds;

    private String cause;

    @TableField("settled_at")
    private LocalDateTime settledAt;

    private String status;

    private int attempts;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("sent_at")
    private LocalDateTime sentAt;
}
