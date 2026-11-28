package org.example.todobackend.module.focus.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/**
 * 周统计中的单日专注。
 */
@Schema(name = "DailyFocusDay", description = "单日专注")
public record DailyFocusDay(

        @Schema(description = "日期", example = "2026-11-23")
        LocalDate date,

        @Schema(description = "专注秒数", example = "1800")
        long focusSeconds,

        @Schema(description = "专注分钟数", example = "30")
        long focusMinutes) {
}
