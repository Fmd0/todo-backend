package org.example.todobackend.module.focus.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/**
 * 当前用户有效连续专注天数。
 */
@Schema(name = "FocusStreakResponse", description = "连续专注天数与今日进度")
public record FocusStreakResponse(

        @Schema(description = "有效连续专注天数", example = "12")
        int currentStreakDays,

        @Schema(description = "最近一次达标日期；无记录为 null", example = "2026-11-26", nullable = true)
        LocalDate lastQualifiedDate,

        @Schema(description = "今日已累计专注秒数", example = "300")
        long todayFocusSeconds,

        @Schema(description = "今日是否已达到 120 秒", example = "true")
        boolean todayQualified,

        @Schema(description = "今日达标目标秒数", example = "120")
        int todayTargetSeconds) {
}
