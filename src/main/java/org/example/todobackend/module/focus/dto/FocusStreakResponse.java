package org.example.todobackend.module.focus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "FocusStreakResponse", description = "连续专注天数与今日进度")
public class FocusStreakResponse {

    @Schema(description = "有效连续专注天数", example = "12")
    private int currentStreakDays;

    @Schema(description = "最近一次达标日期；无记录为 null", example = "2026-11-26", nullable = true)
    private LocalDate lastQualifiedDate;

    @Schema(description = "今日已累计专注秒数", example = "300")
    private long todayFocusSeconds;

    @Schema(description = "今日是否已达到 120 秒", example = "true")
    private boolean todayQualified;

    @Schema(description = "今日达标目标秒数", example = "120")
    private int todayTargetSeconds;
}
