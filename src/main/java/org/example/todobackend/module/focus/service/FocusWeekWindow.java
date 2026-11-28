package org.example.todobackend.module.focus.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

/**
 * 个人周统计窗口；上海自然周，数据库边界为 UTC。
 */
public record FocusWeekWindow(LocalDate weekStart,
                              LocalDate weekEnd,
                              LocalDateTime currentStartUtc,
                              LocalDateTime currentEndUtc,
                              LocalDateTime previousStartUtc,
                              LocalDateTime previousEndUtc) {

    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    public static FocusWeekWindow of(Instant now) {
        LocalDate today = now.atZone(ZONE).toLocalDate();
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        ZonedDateTime currentStart = monday.atStartOfDay(ZONE);
        ZonedDateTime currentEnd = currentStart.plusWeeks(1);
        ZonedDateTime previousStart = currentStart.minusWeeks(1);
        return new FocusWeekWindow(
                monday,
                monday.plusDays(6),
                utc(currentStart),
                utc(currentEnd),
                utc(previousStart),
                utc(currentStart));
    }

    private static LocalDateTime utc(ZonedDateTime value) {
        return LocalDateTime.ofInstant(value.toInstant(), ZoneOffset.UTC);
    }
}
