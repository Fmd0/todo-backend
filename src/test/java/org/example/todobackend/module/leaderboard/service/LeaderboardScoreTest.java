package org.example.todobackend.module.leaderboard.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LeaderboardScoreTest {

    private static final long DAILY_WINDOW_SECONDS = 86_400L;

    private static final long WEEKLY_WINDOW_SECONDS = 604_800L;

    @Test
    void sameFocusSecondsEarlierAchieverGetsHigherScore() {
        long earlier = LeaderboardScore.encode(300, DAILY_WINDOW_SECONDS, 100);
        long later = LeaderboardScore.encode(300, DAILY_WINDOW_SECONDS, 200);

        assertThat(earlier).isGreaterThan(later);
        assertThat(LeaderboardScore.focusSeconds(earlier)).isEqualTo(300);
        assertThat(LeaderboardScore.focusSeconds(later)).isEqualTo(300);
    }

    @Test
    void focusSecondsAlwaysDominateTieOffset() {
        long slower = LeaderboardScore.encode(300, WEEKLY_WINDOW_SECONDS, 0);
        long faster = LeaderboardScore.encode(301, WEEKLY_WINDOW_SECONDS, WEEKLY_WINDOW_SECONDS);

        assertThat(faster).isGreaterThan(slower);
    }

    @Test
    void tieOffsetIsClampedToWindow() {
        assertThat(LeaderboardScore.encode(100, DAILY_WINDOW_SECONDS, -1))
            .isEqualTo(LeaderboardScore.encode(100, DAILY_WINDOW_SECONDS, 0));
        assertThat(LeaderboardScore.encode(100, DAILY_WINDOW_SECONDS, DAILY_WINDOW_SECONDS + 1))
            .isEqualTo(LeaderboardScore.encode(100, DAILY_WINDOW_SECONDS, DAILY_WINDOW_SECONDS));
    }

    @Test
    void rejectsWindowOutOfEncodingRange() {
        assertThatThrownBy(() -> LeaderboardScore.encode(100, 1_000_000L, 0))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
