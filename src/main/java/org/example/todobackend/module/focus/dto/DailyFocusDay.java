package org.example.todobackend.module.focus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "DailyFocusDay", description = "单日专注")
public class DailyFocusDay {

    @Schema(description = "日期", example = "2026-11-23")
    private LocalDate date;

    @Schema(description = "专注秒数", example = "1800")
    private long focusSeconds;

    @Schema(description = "专注分钟数", example = "30")
    private long focusMinutes;
}
