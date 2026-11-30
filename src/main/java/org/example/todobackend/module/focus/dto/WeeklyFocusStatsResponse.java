package org.example.todobackend.module.focus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "WeeklyFocusStatsResponse", description = "当前自然周每日专注")
public class WeeklyFocusStatsResponse {

    @Schema(description = "本周周一", example = "2026-11-23")
    private LocalDate weekStart;

    @Schema(description = "本周周日", example = "2026-11-29")
    private LocalDate weekEnd;

    @Schema(description = "本周合计秒数", example = "12345")
    private long totalSeconds;

    @Schema(description = "本周合计分钟数", example = "205")
    private long totalMinutes;

    @Schema(description = "上一周合计秒数", example = "10450")
    private long previousWeekTotalSeconds;

    @Schema(description = "固定 7 天，周一至周日")
    private List<DailyFocusDay> days;
}
