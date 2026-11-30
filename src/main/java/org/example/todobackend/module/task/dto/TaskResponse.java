package org.example.todobackend.module.task.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "TaskResponse", description = "任务对象")
public class TaskResponse {

    @Schema(description = "任务 ID（UUID v4）", example = "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10")
    private String id;

    @Schema(description = "任务标题", example = "写周报")
    private String title;

    @Schema(description = "计划专注时长（分钟）", example = "30")
    private int durationMinutes;

    @Schema(description = "时间段", example = "afternoon")
    private String timeType;

    @Schema(description = "归属日期", example = "2026-11-25")
    private String date;

    @Schema(description = "任务图标 emoji；无值时省略", example = "📝")
    private String emoji;

    @Schema(description = "图标背景", example = "afternoon")
    private String iconTone;

    @Schema(description = "备注；无值时省略", example = "先整理数据")
    private String notes;

    @Schema(description = "是否完成，由专注模块维护", example = "false")
    private boolean completed;

    @Schema(description = "累计专注秒数，由专注模块维护", example = "600")
    private long focusedSeconds;

    @Schema(description = "创建时间（UTC）", example = "2026-11-25T01:00:00.000Z")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant createdAt;

    @Schema(description = "更新时间（UTC）", example = "2026-11-25T01:10:00.000Z")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant updatedAt;
}
