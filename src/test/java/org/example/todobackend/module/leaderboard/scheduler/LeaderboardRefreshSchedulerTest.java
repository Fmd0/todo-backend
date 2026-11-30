package org.example.todobackend.module.leaderboard.scheduler;

import org.example.todobackend.module.leaderboard.service.LeaderboardRefreshService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class LeaderboardRefreshSchedulerTest {

    private final LeaderboardRefreshService refreshService = mock(LeaderboardRefreshService.class);
    private final LeaderboardRefreshScheduler scheduler = new LeaderboardRefreshScheduler(refreshService);

    @Test
    void dailyAndWeeklyRefreshIndependently() {
        scheduler.refreshDaily();
        scheduler.refreshWeekly();

        verify(refreshService).refreshDaily();
        verify(refreshService).refreshWeekly();
    }

    @Test
    void dailyFailureIsContainedAndWeeklyStillRuns() {
        doThrow(new RuntimeException("boom")).when(refreshService).refreshDaily();

        assertDoesNotThrow(scheduler::refreshDaily);
        scheduler.refreshWeekly();

        verify(refreshService).refreshDaily();
        verify(refreshService).refreshWeekly();
    }
}
