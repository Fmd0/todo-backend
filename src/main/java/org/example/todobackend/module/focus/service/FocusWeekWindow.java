package org.example.todobackend.module.focus.service;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

@Getter
@AllArgsConstructor
public class FocusWeekWindow {

    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final LocalDate weekStart;

    private final LocalDate weekEnd;

    private final LocalDateTime currentStartUtc;

    private final LocalDateTime currentEndUtc;

    private final LocalDateTime previousStartUtc;

    private final LocalDateTime previousEndUtc;

    public static FocusWeekWindow of(Instant now) {
        LocalDate today = now.atZone(ZONE).toLocalDate();
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        ZonedDateTime currentStart = monday.atStartOfDay(ZONE);
        ZonedDateTime currentEnd = currentStart.plusWeeks(1);
        ZonedDateTime previousStart = currentStart.minusWeeks(1);
        return new FocusWeekWindow(monday, monday.plusDays(6), utc(currentStart), utc(currentEnd), utc(previousStart),
                                   utc(currentStart));
    }

    private static LocalDateTime utc(ZonedDateTime value) {
        return LocalDateTime.ofInstant(value.toInstant(), ZoneOffset.UTC);
    }
}
