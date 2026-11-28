package org.example.todobackend.module.focus.reward;

import org.example.todobackend.module.focus.entity.UserFocusDaily;
import org.example.todobackend.module.focus.entity.UserFocusStreak;
import org.example.todobackend.module.focus.mapper.UserFocusDailyMapper;
import org.example.todobackend.module.focus.mapper.UserFocusStreakMapper;
import org.example.todobackend.module.focus.outbox.FocusSettledEvent;
import org.example.todobackend.module.mall.service.MallService;
import org.example.todobackend.module.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FocusRewardConsumerServiceTest {

    private static final String USER_ID = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";
    private static final String EVENT_ID = "b1c2d3e4-f5a6-4b7c-8d9e-0f1a2b3c4d5e";
    private static final String SESSION_ID = "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f";
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 27);
    private static final Instant SETTLED_AT = Instant.parse("2026-11-27T13:00:00Z");
    private static final Instant NOW = Instant.parse("2026-11-27T14:00:00Z");

    @Mock
    private MallService mallService;
    @Mock
    private UserService userService;
    @Mock
    private UserFocusDailyMapper dailyMapper;
    @Mock
    private UserFocusStreakMapper streakMapper;

    private FocusRewardConsumerService service;

    @BeforeEach
    void setUp() {
        service = new FocusRewardConsumerService(mallService, userService, dailyMapper, streakMapper,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void firstEventWritesPointsDailyAndStreak() {
        when(mallService.addFocusReward(eq(USER_ID), eq(300L), eq(SESSION_ID), eq(EVENT_ID), any()))
                .thenReturn(true);
        when(dailyMapper.selectForUpdate(USER_ID, TODAY)).thenReturn(null);
        when(dailyMapper.insert(any(UserFocusDaily.class))).thenReturn(1);

        service.handle(event(30));

        ArgumentCaptor<UserFocusDaily> dailyCaptor = ArgumentCaptor.forClass(UserFocusDaily.class);
        verify(dailyMapper).insert(dailyCaptor.capture());
        assertThat(dailyCaptor.getValue().getFocusSeconds()).isEqualTo(30);
        assertThat(dailyCaptor.getValue().isQualified()).isFalse();
        assertThat(dailyCaptor.getValue().getQualifiedAt()).isNull();
        verify(streakMapper, never()).insert(any());
        verify(userService).lockUser(USER_ID);
    }

    @Test
    void reaching120SecondsQualifiesAndStartsStreak() {
        UserFocusDaily daily = daily(110, false);
        when(mallService.addFocusReward(any(), anyLong(), any(), any(), any())).thenReturn(true);
        when(dailyMapper.selectForUpdate(USER_ID, TODAY)).thenReturn(daily);
        when(dailyMapper.update(any(UserFocusDaily.class))).thenReturn(1);
        when(streakMapper.selectForUpdate(USER_ID)).thenReturn(null);
        when(streakMapper.insert(any(UserFocusStreak.class))).thenReturn(1);

        service.handle(event(10));

        ArgumentCaptor<UserFocusDaily> dailyCaptor = ArgumentCaptor.forClass(UserFocusDaily.class);
        verify(dailyMapper).update(dailyCaptor.capture());
        assertThat(dailyCaptor.getValue().getFocusSeconds()).isEqualTo(120);
        assertThat(dailyCaptor.getValue().isQualified()).isTrue();
        assertThat(dailyCaptor.getValue().getQualifiedAt())
                .isEqualTo(LocalDateTime.ofInstant(SETTLED_AT, ZoneOffset.UTC));
        ArgumentCaptor<UserFocusStreak> streakCaptor = ArgumentCaptor.forClass(UserFocusStreak.class);
        verify(streakMapper).insert(streakCaptor.capture());
        assertThat(streakCaptor.getValue().getCurrentStreakDays()).isEqualTo(1);
        assertThat(streakCaptor.getValue().getLastQualifiedDate()).isEqualTo(TODAY);
    }

    @Test
    void oneShortOfTargetDoesNotQualify() {
        UserFocusDaily daily = daily(118, false);
        when(mallService.addFocusReward(any(), anyLong(), any(), any(), any())).thenReturn(true);
        when(dailyMapper.selectForUpdate(USER_ID, TODAY)).thenReturn(daily);
        when(dailyMapper.update(any(UserFocusDaily.class))).thenReturn(1);

        service.handle(event(1));

        assertThat(daily.getFocusSeconds()).isEqualTo(119);
        assertThat(daily.isQualified()).isFalse();
        verify(streakMapper, never()).selectForUpdate(any());
    }

    @Test
    void previousQualificationDoesNotIncreaseAgain() {
        UserFocusDaily daily = daily(200, true);
        when(mallService.addFocusReward(any(), anyLong(), any(), any(), any())).thenReturn(true);
        when(dailyMapper.selectForUpdate(USER_ID, TODAY)).thenReturn(daily);
        when(dailyMapper.update(any(UserFocusDaily.class))).thenReturn(1);

        service.handle(event(10));

        assertThat(daily.getFocusSeconds()).isEqualTo(210);
        verify(streakMapper, never()).selectForUpdate(any());
    }

    @Test
    void duplicatePointEventDoesNotUpdateDailyOrStreak() {
        when(mallService.addFocusReward(any(), anyLong(), any(), any(), any())).thenReturn(false);

        service.handle(event(30));

        verify(dailyMapper, never()).selectForUpdate(any(), any());
        verify(dailyMapper, never()).insert(any());
        verify(dailyMapper, never()).update(any());
        verify(streakMapper, never()).selectForUpdate(any());
    }

    @Test
    void yesterdayStreakIncrementsAndOlderStreakResets() {
        UserFocusDaily daily = daily(110, false);
        when(mallService.addFocusReward(any(), anyLong(), any(), any(), any())).thenReturn(true);
        when(dailyMapper.selectForUpdate(USER_ID, TODAY)).thenReturn(daily);
        when(dailyMapper.update(any(UserFocusDaily.class))).thenReturn(1);

        UserFocusStreak yesterday = streak(5, TODAY.minusDays(1));
        when(streakMapper.selectForUpdate(USER_ID)).thenReturn(yesterday);
        when(streakMapper.update(any(UserFocusStreak.class))).thenReturn(1);
        service.handle(event(10));
        assertThat(yesterday.getCurrentStreakDays()).isEqualTo(6);

        UserFocusStreak older = streak(5, TODAY.minusDays(3));
        when(dailyMapper.selectForUpdate(USER_ID, TODAY)).thenReturn(daily(110, false));
        when(streakMapper.selectForUpdate(USER_ID)).thenReturn(older);
        service.handle(event(10));
        assertThat(older.getCurrentStreakDays()).isEqualTo(1);
    }

    @Test
    void outOfOrderQualificationUpdatesDailyButNotStreak() {
        UserFocusDaily daily = daily(110, false);
        when(mallService.addFocusReward(any(), anyLong(), any(), any(), any())).thenReturn(true);
        when(dailyMapper.selectForUpdate(USER_ID, TODAY)).thenReturn(daily);
        when(dailyMapper.update(any(UserFocusDaily.class))).thenReturn(1);
        UserFocusStreak future = streak(9, TODAY.plusDays(1));
        when(streakMapper.selectForUpdate(USER_ID)).thenReturn(future);

        service.handle(event(10));

        assertThat(daily.getFocusSeconds()).isEqualTo(120);
        assertThat(daily.isQualified()).isTrue();
        verify(streakMapper, never()).update(any());
    }

    private FocusSettledEvent event(int deltaSeconds) {
        return new FocusSettledEvent(1, EVENT_ID, SESSION_ID, USER_ID, null,
                deltaSeconds, 600, "heartbeat", SETTLED_AT);
    }

    private UserFocusDaily daily(long seconds, boolean qualified) {
        UserFocusDaily daily = new UserFocusDaily();
        daily.setUserId(USER_ID);
        daily.setFocusDate(TODAY);
        daily.setFocusSeconds(seconds);
        daily.setQualified(qualified);
        daily.setQualifiedAt(qualified ? LocalDateTime.of(2026, 11, 27, 12, 0) : null);
        return daily;
    }

    private UserFocusStreak streak(int days, LocalDate last) {
        UserFocusStreak streak = new UserFocusStreak();
        streak.setUserId(USER_ID);
        streak.setCurrentStreakDays(days);
        streak.setLastQualifiedDate(last);
        return streak;
    }
}
