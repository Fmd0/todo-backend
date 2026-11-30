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

        assertThat(response.getWeekStart()).isEqualTo(LocalDate.of(2026, 11, 23));
        assertThat(response.getWeekEnd()).isEqualTo(LocalDate.of(2026, 11, 29));
        assertThat(response.getTotalSeconds()).isEqualTo(5100);
        assertThat(response.getTotalMinutes()).isEqualTo(85);
        assertThat(response.getPreviousWeekTotalSeconds()).isEqualTo(10450);
        assertThat(response.getDays()).hasSize(7);
        assertThat(response.getDays().get(0).getDate()).isEqualTo(LocalDate.of(2026, 11, 23));
        assertThat(response.getDays().get(0).getFocusSeconds()).isEqualTo(1800);
        assertThat(response.getDays().get(0).getFocusMinutes()).isEqualTo(30);
        assertThat(response.getDays().get(2).getFocusSeconds()).isZero();
        assertThat(response.getDays().get(6).getDate()).isEqualTo(LocalDate.of(2026, 11, 29));
    }

    @Test
    void weeklyStatsNoRowsReturnsSevenZeros() {
        when(focusStatsMapper.sumDaily(eq(USER_ID), any(), any())).thenReturn(List.of());
        when(focusStatsMapper.sumSeconds(eq(USER_ID), any(), any())).thenReturn(null);

        WeeklyFocusStatsResponse response = service.getWeekly(USER_ID);

        assertThat(response.getTotalSeconds()).isZero();
        assertThat(response.getPreviousWeekTotalSeconds()).isZero();
        assertThat(response.getDays()).hasSize(7).allMatch(day -> day.getFocusSeconds() == 0);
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

        assertThat(response.getCurrentStreakDays()).isEqualTo(12);
        assertThat(response.getLastQualifiedDate()).isEqualTo(LocalDate.of(2026, 11, 27));
        assertThat(response.getTodayFocusSeconds()).isEqualTo(300);
        assertThat(response.isTodayQualified()).isTrue();
        assertThat(response.getTodayTargetSeconds()).isEqualTo(120);
    }

    @Test
    void streakYesterdayStillEffectiveButOlderExpires() {
        UserFocusStreak yesterday = new UserFocusStreak();
        yesterday.setCurrentStreakDays(8);
        yesterday.setLastQualifiedDate(LocalDate.of(2026, 11, 26));
        when(streakMapper.selectByUserId(USER_ID)).thenReturn(yesterday);

        assertThat(service.getStreak(USER_ID).getCurrentStreakDays()).isEqualTo(8);

        UserFocusStreak older = new UserFocusStreak();
        older.setCurrentStreakDays(8);
        older.setLastQualifiedDate(LocalDate.of(2026, 11, 25));
        when(streakMapper.selectByUserId(USER_ID)).thenReturn(older);

        assertThat(service.getStreak(USER_ID).getCurrentStreakDays()).isZero();
    }

    @Test
    void newUserHasZeroStreakAndZeroToday() {
        when(streakMapper.selectByUserId(USER_ID)).thenReturn(null);
        when(dailyMapper.selectByUserAndDate(USER_ID, LocalDate.of(2026, 11, 27))).thenReturn(null);

        FocusStreakResponse response = service.getStreak(USER_ID);

        assertThat(response.getCurrentStreakDays()).isZero();
        assertThat(response.getLastQualifiedDate()).isNull();
        assertThat(response.getTodayFocusSeconds()).isZero();
        assertThat(response.isTodayQualified()).isFalse();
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
