package org.example.todobackend.module.leaderboard.scheduler;

import org.example.todobackend.module.leaderboard.service.LeaderboardRefreshService;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;

import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class LeaderboardRefreshSchedulerTest {

    private final LeaderboardRefreshService refreshService = mock(LeaderboardRefreshService.class);

    @Test
    void dailyAndWeeklyAreSubmittedIndependently() {
        LeaderboardRefreshScheduler scheduler = new LeaderboardRefreshScheduler(refreshService, Runnable::run);

        scheduler.scheduleDaily();
        scheduler.scheduleWeekly();

        verify(refreshService).refreshDaily();
        verify(refreshService).refreshWeekly();
    }

    @Test
    void sameBoardSkipsWhilePreviousRunIsActive() {
        AtomicReference<Runnable> submitted = new AtomicReference<>();
        TaskExecutor executor = submitted::set;
        LeaderboardRefreshScheduler scheduler = new LeaderboardRefreshScheduler(refreshService, executor);

        scheduler.scheduleDaily();
        scheduler.scheduleDaily();
        verify(refreshService, times(0)).refreshDaily();

        submitted.get().run();
        verify(refreshService).refreshDaily();

        scheduler.scheduleDaily();
        submitted.get().run();
        verify(refreshService, times(2)).refreshDaily();
    }

    @Test
    void rejectedTaskResetsRunningFlagForNextRound() {
        AtomicReference<Runnable> submitted = new AtomicReference<>();
        TaskExecutor executor = submitted::set;
        LeaderboardRefreshScheduler scheduler = new LeaderboardRefreshScheduler(refreshService, executor);

        scheduler.scheduleDaily();
        submitted.get().run();

        TaskExecutor rejecting = command -> {
            throw new TaskRejectedException("full");
        };
        LeaderboardRefreshScheduler rejectingScheduler =
                new LeaderboardRefreshScheduler(refreshService, rejecting);
        rejectingScheduler.scheduleDaily();
        scheduler.scheduleDaily();
        submitted.get().run();

        verify(refreshService, times(2)).refreshDaily();
    }
}
