package org.example.todobackend.module.focus.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

/**
 * 个人近一周专注统计。
 */
@Schema(name = "WeeklyFocusStatsResponse", description = "当前自然周每日专注")
public record WeeklyFocusStatsResponse(

        @Schema(description = "本周周一", example = "2026-11-23")
        LocalDate weekStart,

        @Schema(description = "本周周日", example = "2026-11-29")
        LocalDate weekEnd,

        @Schema(description = "本周合计秒数", example = "12345")
        long totalSeconds,

        @Schema(description = "本周合计分钟数", example = "205")
        long totalMinutes,

        @Schema(description = "上一周合计秒数", example = "10450")
        long previousWeekTotalSeconds,

        @Schema(description = "固定 7 天，周一至周日")
        List<DailyFocusDay> days) {
}
