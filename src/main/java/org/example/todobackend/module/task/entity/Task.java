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

@Getter
@Setter
@TableName("tasks")
public class Task {

    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    @TableField("user_id")
    private String userId;

    private String title;

    @TableField("duration_minutes")
    private int durationMinutes;

    @TableField("time_type")
    private String timeType;

    @TableField("task_date")
    private LocalDate taskDate;

    private String emoji;

    @TableField("icon_tone")
    private String iconTone;

    private String notes;

    private boolean completed;

    @TableField("focused_seconds")
    private long focusedSeconds;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT)
    private LocalDateTime updatedAt;
}
