package org.example.todobackend.module.leaderboard.service;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

@Getter
@AllArgsConstructor
public class LeaderboardWindow {

    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("M月d日 EEEE",
                                                                                   Locale.SIMPLIFIED_CHINESE);

    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("M月d日", Locale.SIMPLIFIED_CHINESE);

    private final LeaderboardPeriod period;

    private final LocalDateTime startUtc;

    private final LocalDateTime endUtc;

    private final String keySuffix;

    private final String periodLabel;

    private final Duration ttl;

    public static LeaderboardWindow of(LeaderboardPeriod period, Instant now) {
        ZonedDateTime shanghaiNow = now.atZone(ZONE);
        LocalDate date = shanghaiNow.toLocalDate();
        if (period == LeaderboardPeriod.DAILY) {
            ZonedDateTime start = date.atStartOfDay(ZONE);
            return window(period, start, start.plusDays(1), date.toString(), date.format(DAY_LABEL),
                          Duration.ofDays(2));
        }
        LocalDate monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        ZonedDateTime start = monday.atStartOfDay(ZONE);
        String label = monday.format(MONTH_DAY) + " - " + monday.plusDays(6).format(MONTH_DAY);
        return window(period, start, start.plusWeeks(1), monday.toString(), label, Duration.ofDays(14));
    }

    public String zsetKey() {
        return period.zsetKey(keySuffix);
    }

    public String metaKey() {
        return period.metaKey(keySuffix);
    }

    private static LeaderboardWindow window(LeaderboardPeriod period, ZonedDateTime start, ZonedDateTime end,
                                            String keySuffix, String label, Duration ttl) {
        return new LeaderboardWindow(period, LocalDateTime.ofInstant(start.toInstant(), ZoneOffset.UTC),
                                     LocalDateTime.ofInstant(end.toInstant(), ZoneOffset.UTC), keySuffix, label, ttl);
    }
}
