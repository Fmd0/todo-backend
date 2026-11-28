package org.example.todobackend.module.focus.service;

import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.focus.dto.FocusStreakResponse;
import org.example.todobackend.module.focus.dto.WeeklyFocusStatsResponse;
import org.example.todobackend.module.focus.entity.UserFocusDaily;
import org.example.todobackend.module.focus.entity.UserFocusStreak;
import org.example.todobackend.module.focus.mapper.DailyFocusAggregate;
import org.example.todobackend.module.focus.mapper.FocusStatsMapper;
import org.example.todobackend.module.focus.mapper.UserFocusDailyMapper;
import org.example.todobackend.module.focus.mapper.UserFocusStreakMapper;
import org.example.todobackend.module.focus.service.impl.FocusStatsServiceImpl;
import org.example.todobackend.module.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FocusStatsServiceImplTest {

    private static final String USER_ID = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";
    private static final Instant NOW = Instant.parse("2026-11-27T13:00:00Z");

    @Mock
    private FocusStatsMapper focusStatsMapper;
    @Mock
    private UserFocusDailyMapper dailyMapper;
    @Mock
    private UserFocusStreakMapper streakMapper;
    @Mock
    private UserService userService;

    private FocusStatsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new FocusStatsServiceImpl(focusStatsMapper, dailyMapper, streakMapper,
                userService, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void weeklyStatsFillSevenDaysAndPreviousWeek() {
        DailyFocusAggregate monday = daily(LocalDate.of(2026, 11, 23), 1800);
        DailyFocusAggregate tuesday = daily(LocalDate.of(2026, 11, 24), 3300);
        when(focusStatsMapper.sumDaily(eq(USER_ID), any(), any())).thenReturn(List.of(monday, tuesday));
        when(focusStatsMapper.sumSeconds(eq(USER_ID), any(), any())).thenReturn(10450L);

        WeeklyFocusStatsResponse response = service.getWeekly(USER_ID);

        assertThat(response.weekStart()).isEqualTo(LocalDate.of(2026, 11, 23));
        assertThat(response.weekEnd()).isEqualTo(LocalDate.of(2026, 11, 29));
        assertThat(response.totalSeconds()).isEqualTo(5100);
        assertThat(response.totalMinutes()).isEqualTo(85);
        assertThat(response.previousWeekTotalSeconds()).isEqualTo(10450);
        assertThat(response.days()).hasSize(7);
        assertThat(response.days().get(0).date()).isEqualTo(LocalDate.of(2026, 11, 23));
        assertThat(response.days().get(0).focusSeconds()).isEqualTo(1800);
        assertThat(response.days().get(0).focusMinutes()).isEqualTo(30);
        assertThat(response.days().get(2).focusSeconds()).isZero();
        assertThat(response.days().get(6).date()).isEqualTo(LocalDate.of(2026, 11, 29));
    }

    @Test
    void weeklyStatsNoRowsReturnsSevenZeros() {
        when(focusStatsMapper.sumDaily(eq(USER_ID), any(), any())).thenReturn(List.of());
        when(focusStatsMapper.sumSeconds(eq(USER_ID), any(), any())).thenReturn(null);

        WeeklyFocusStatsResponse response = service.getWeekly(USER_ID);

        assertThat(response.totalSeconds()).isZero();
        assertThat(response.previousWeekTotalSeconds()).isZero();
        assertThat(response.days()).hasSize(7).allMatch(day -> day.focusSeconds() == 0);
    }

    @Test
    void streakTodayOrYesterdayIsEffective() {
        UserFocusDaily daily = new UserFocusDaily();
        daily.setFocusSeconds(300);
        daily.setQualified(true);
        UserFocusStreak streak = new UserFocusStreak();
        streak.setCurrentStreakDays(12);
        streak.setLastQualifiedDate(LocalDate.of(2026, 11, 27));
        when(dailyMapper.selectByUserAndDate(USER_ID, LocalDate.of(2026, 11, 27))).thenReturn(daily);
        when(streakMapper.selectByUserId(USER_ID)).thenReturn(streak);

        FocusStreakResponse response = service.getStreak(USER_ID);

        assertThat(response.currentStreakDays()).isEqualTo(12);
        assertThat(response.lastQualifiedDate()).isEqualTo(LocalDate.of(2026, 11, 27));
        assertThat(response.todayFocusSeconds()).isEqualTo(300);
        assertThat(response.todayQualified()).isTrue();
        assertThat(response.todayTargetSeconds()).isEqualTo(120);
    }

    @Test
    void streakYesterdayStillEffectiveButOlderExpires() {
        UserFocusStreak yesterday = new UserFocusStreak();
        yesterday.setCurrentStreakDays(8);
        yesterday.setLastQualifiedDate(LocalDate.of(2026, 11, 26));
        when(streakMapper.selectByUserId(USER_ID)).thenReturn(yesterday);

        assertThat(service.getStreak(USER_ID).currentStreakDays()).isEqualTo(8);

        UserFocusStreak older = new UserFocusStreak();
        older.setCurrentStreakDays(8);
        older.setLastQualifiedDate(LocalDate.of(2026, 11, 25));
        when(streakMapper.selectByUserId(USER_ID)).thenReturn(older);

        assertThat(service.getStreak(USER_ID).currentStreakDays()).isZero();
    }

    @Test
    void newUserHasZeroStreakAndZeroToday() {
        when(streakMapper.selectByUserId(USER_ID)).thenReturn(null);
        when(dailyMapper.selectByUserAndDate(USER_ID, LocalDate.of(2026, 11, 27))).thenReturn(null);

        FocusStreakResponse response = service.getStreak(USER_ID);

        assertThat(response.currentStreakDays()).isZero();
        assertThat(response.lastQualifiedDate()).isNull();
        assertThat(response.todayFocusSeconds()).isZero();
        assertThat(response.todayQualified()).isFalse();
    }

    @Test
    void missingUserReturns401() {
        when(userService.getCurrentUser(USER_ID))
                .thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录"));

        assertThatThrownBy(() -> service.getStreak(USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    private DailyFocusAggregate daily(LocalDate date, long seconds) {
        DailyFocusAggregate aggregate = new DailyFocusAggregate();
        aggregate.setFocusDate(date);
        aggregate.setFocusSeconds(seconds);
        return aggregate;
    }
}
