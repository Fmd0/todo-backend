package org.example.todobackend.module.task.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 活跃专注会话绑定的任务只读摘要，不通过任务接口暴露额外字段。
 */
@Schema(name = "FocusTaskSummary", description = "活跃专注关联任务摘要")
public record FocusTaskSummary(

        @Schema(description = "任务 ID", example = "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10")
        String id,

        @Schema(description = "任务标题", example = "写周报")
        String title,

        @Schema(description = "任务 emoji；无值时不返回", example = "📝")
        @JsonInclude(JsonInclude.Include.NON_EMPTY)
        String emoji,

        @Schema(description = "图标背景枚举", example = "afternoon")
        String iconTone,

        @Schema(description = "计划时长（分钟）", example = "30")
        int durationMinutes,

        @Schema(description = "已累计专注秒数", example = "600")
        long focusedSeconds,

        @Schema(description = "任务是否已完成", example = "false")
        boolean completed) {
}
