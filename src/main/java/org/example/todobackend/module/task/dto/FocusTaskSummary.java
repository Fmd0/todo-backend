package org.example.todobackend.module.task.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "FocusTaskSummary", description = "活跃专注关联任务摘要")
public class FocusTaskSummary {

    @Schema(description = "任务 ID", example = "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10")
    private String id;

    @Schema(description = "任务标题", example = "写周报")
    private String title;

    @Schema(description = "任务 emoji；无值时不返回", example = "📝")
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private String emoji;

    @Schema(description = "图标背景枚举", example = "afternoon")
    private String iconTone;

    @Schema(description = "计划时长（分钟）", example = "30")
    private int durationMinutes;

    @Schema(description = "已累计专注秒数", example = "600")
    private long focusedSeconds;

    @Schema(description = "任务是否已完成", example = "false")
    private boolean completed;
}
