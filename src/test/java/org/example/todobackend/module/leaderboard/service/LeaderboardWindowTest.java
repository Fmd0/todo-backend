package org.example.todobackend.module.leaderboard.service;

import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LeaderboardWindowTest {

    private static final Instant NOW = Instant.parse("2026-11-27T13:30:00Z");

    @Test
    void dailyWindowUsesShanghaiDayAndUtcDatabaseBounds() {
        LeaderboardWindow window = LeaderboardWindow.of(LeaderboardPeriod.DAILY, NOW);

        assertThat(window.getKeySuffix()).isEqualTo("2026-11-27");
        assertThat(window.getPeriodLabel()).isEqualTo("11月27日 星期五");
        assertThat(window.getStartUtc()).isEqualTo(LocalDateTime.of(2026, 11, 26, 16, 0));
        assertThat(window.getEndUtc()).isEqualTo(LocalDateTime.of(2026, 11, 27, 16, 0));
        assertThat(window.getTtl()).isEqualTo(Duration.ofDays(2));
        assertThat(window.zsetKey()).isEqualTo("leaderboard:daily:zset:2026-11-27");
        assertThat(window.metaKey()).isEqualTo("leaderboard:daily:meta:2026-11-27");
    }

    @Test
    void weeklyWindowStartsMondayAndUsesShanghaiWeek() {
        LeaderboardWindow window = LeaderboardWindow.of(LeaderboardPeriod.WEEKLY, NOW);

        assertThat(window.getKeySuffix()).isEqualTo("2026-11-23");
        assertThat(window.getPeriodLabel()).isEqualTo("11月23日 - 11月29日");
        assertThat(window.getStartUtc()).isEqualTo(LocalDateTime.of(2026, 11, 22, 16, 0));
        assertThat(window.getEndUtc()).isEqualTo(LocalDateTime.of(2026, 11, 29, 16, 0));
        assertThat(window.getTtl()).isEqualTo(Duration.ofDays(14));
        assertThat(window.zsetKey()).isEqualTo("leaderboard:weekly:zset:2026-11-23");
    }

    @Test
    void shanghaiMidnightBelongsToNewDay() {
        LeaderboardWindow window = LeaderboardWindow.of(
                LeaderboardPeriod.DAILY, Instant.parse("2026-11-26T16:00:00Z"));

        assertThat(window.getKeySuffix()).isEqualTo("2026-11-27");
        assertThat(window.getStartUtc()).isEqualTo(LocalDateTime.of(2026, 11, 26, 16, 0));
    }

    @Test
    void invalidPeriodReturnsValidationError() {
        assertThatThrownBy(() -> LeaderboardPeriod.parse("monthly"))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(exception.getFields()).containsEntry("period",
                            "period 必须是 daily 或 weekly");
                });
        assertThatThrownBy(() -> LeaderboardPeriod.parse(null))
                .isInstanceOf(BusinessException.class);
    }
}
