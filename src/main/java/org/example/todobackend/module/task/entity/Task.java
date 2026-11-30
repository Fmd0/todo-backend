package org.example.todobackend.module.task.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 任务表实体，与 {@code tasks} 表一一对应。
 *
 * <p>{@code userId} 不出现在接口响应中；{@code completed}、{@code focusedSeconds}
 * 由专注模块维护，任务接口只读。</p>
 */
@Getter
@Setter
@TableName("tasks")
public class Task {

    /**
     * UUID v4 字符串，服务端生成。
     */
    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    /**
     * 归属用户 ID，由访问令牌确定，不可修改。
     */
    @TableField("user_id")
    private String userId;

    /**
     * 任务标题。
     */
    private String title;

    /**
     * 计划专注时长（分钟）。
     */
    @TableField("duration_minutes")
    private int durationMinutes;

    /**
     * 时间段枚举。
     */
    @TableField("time_type")
    private String timeType;

    /**
     * 归属日历日，按字面值存取。
     */
    @TableField("task_date")
    private LocalDate taskDate;

    /**
     * 任务图标 emoji，可为空。
     */
    private String emoji;

    /**
     * 图标背景枚举。
     */
    @TableField("icon_tone")
    private String iconTone;

    /**
     * 备注，可为空。
     */
    private String notes;

    /**
     * 是否完成，由专注模块维护。
     */
    private boolean completed;

    /**
     * 累计专注秒数，由专注模块维护。
     */
    @TableField("focused_seconds")
    private long focusedSeconds;

    /**
     * 创建时间（UTC），创建后不变。
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 更新时间（UTC），每次成功 PUT 刷新。
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT)
    private LocalDateTime updatedAt;
}
