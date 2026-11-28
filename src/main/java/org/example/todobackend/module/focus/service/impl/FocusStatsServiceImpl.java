package org.example.todobackend.module.focus.service.impl;

import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.focus.dto.DailyFocusDay;
import org.example.todobackend.module.focus.dto.FocusStreakResponse;
import org.example.todobackend.module.focus.dto.WeeklyFocusStatsResponse;
import org.example.todobackend.module.focus.entity.UserFocusDaily;
import org.example.todobackend.module.focus.entity.UserFocusStreak;
import org.example.todobackend.module.focus.mapper.DailyFocusAggregate;
import org.example.todobackend.module.focus.mapper.FocusStatsMapper;
import org.example.todobackend.module.focus.mapper.UserFocusDailyMapper;
import org.example.todobackend.module.focus.mapper.UserFocusStreakMapper;
import org.example.todobackend.module.focus.service.FocusStatsService;
import org.example.todobackend.module.focus.service.FocusWeekWindow;
import org.example.todobackend.module.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 个人周专注与连续天数查询，直接读数据库。
 */
@Service
public class FocusStatsServiceImpl implements FocusStatsService {

    private static final int STREAK_TARGET_SECONDS = 120;

    private final FocusStatsMapper focusStatsMapper;
    private final UserFocusDailyMapper dailyMapper;
    private final UserFocusStreakMapper streakMapper;
    private final UserService userService;
    private final Clock clock;

    public FocusStatsServiceImpl(FocusStatsMapper focusStatsMapper,
                                 UserFocusDailyMapper dailyMapper,
                                 UserFocusStreakMapper streakMapper,
                                 UserService userService,
                                 Clock clock) {
        this.focusStatsMapper = focusStatsMapper;
        this.dailyMapper = dailyMapper;
        this.streakMapper = streakMapper;
        this.userService = userService;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public WeeklyFocusStatsResponse getWeekly(String userId) {
        requireUser(userId);
        FocusWeekWindow window = FocusWeekWindow.of(clock.instant());
        List<DailyFocusAggregate> rows = focusStatsMapper.sumDaily(
                userId, window.currentStartUtc(), window.currentEndUtc());
        Map<LocalDate, Long> byDate = new HashMap<>();
        for (DailyFocusAggregate row : rows) {
            byDate.merge(row.getFocusDate(), row.getFocusSeconds(), Long::sum);
        }
        List<DailyFocusDay> days = new ArrayList<>(7);
        long total = 0L;
        for (int i = 0; i < 7; i++) {
            LocalDate date = window.weekStart().plusDays(i);
            long seconds = byDate.getOrDefault(date, 0L);
            total += seconds;
            days.add(new DailyFocusDay(date, seconds, seconds / 60L));
        }
        Long previous = focusStatsMapper.sumSeconds(
                userId, window.previousStartUtc(), window.previousEndUtc());
        return new WeeklyFocusStatsResponse(
                window.weekStart(), window.weekEnd(), total, total / 60L,
                previous == null ? 0L : previous, List.copyOf(days));
    }

    @Override
    @Transactional(readOnly = true)
    public FocusStreakResponse getStreak(String userId) {
        requireUser(userId);
        LocalDate today = clock.instant().atZone(FocusWeekWindow.ZONE).toLocalDate();
        UserFocusDaily daily = dailyMapper.selectByUserAndDate(userId, today);
        UserFocusStreak streak = streakMapper.selectByUserId(userId);
        int currentStreak = effectiveStreak(streak, today);
        return new FocusStreakResponse(
                currentStreak,
                streak == null ? null : streak.getLastQualifiedDate(),
                daily == null ? 0L : daily.getFocusSeconds(),
                daily != null && daily.isQualified(),
                STREAK_TARGET_SECONDS);
    }

    private int effectiveStreak(UserFocusStreak streak, LocalDate today) {
        if (streak == null || streak.getLastQualifiedDate() == null) {
            return 0;
        }
        LocalDate last = streak.getLastQualifiedDate();
        if (last.equals(today) || last.equals(today.minusDays(1))) {
            return streak.getCurrentStreakDays();
        }
        return 0;
    }

    private void requireUser(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录");
        }
        userService.getCurrentUser(userId);
    }
}
