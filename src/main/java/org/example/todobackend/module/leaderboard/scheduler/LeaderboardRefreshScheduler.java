package org.example.todobackend.module.leaderboard.scheduler;

import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.example.todobackend.module.leaderboard.service.LeaderboardRefreshService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class LeaderboardRefreshScheduler {

    private static final String LOCK_AT_MOST_FOR = "PT5M";

    private static final String LOCK_AT_LEAST_FOR = "PT5S";

    private final LeaderboardRefreshService refreshService;

    public LeaderboardRefreshScheduler(LeaderboardRefreshService refreshService) {
        this.refreshService = refreshService;
    }

    @Scheduled(scheduler = "leaderboardDailyTaskScheduler", fixedDelayString = "${app.leaderboard.refresh-interval-ms:20000}", initialDelayString = "${app.leaderboard.initial-delay-ms:0}")
    @SchedulerLock(name = "leaderboard-refresh-daily", lockAtMostFor = LOCK_AT_MOST_FOR, lockAtLeastFor = LOCK_AT_LEAST_FOR)
    public void refreshDaily() {
        try {
            refreshService.refreshDaily();
        } catch (Exception exception) {
            log.error("leaderboard daily refresh failed", exception);
        }
    }

    @Scheduled(scheduler = "leaderboardWeeklyTaskScheduler", fixedDelayString = "${app.leaderboard.refresh-interval-ms:20000}", initialDelayString = "${app.leaderboard.initial-delay-ms:0}")
    @SchedulerLock(name = "leaderboard-refresh-weekly", lockAtMostFor = LOCK_AT_MOST_FOR, lockAtLeastFor = LOCK_AT_LEAST_FOR)
    public void refreshWeekly() {
        try {
            refreshService.refreshWeekly();
        } catch (Exception exception) {
            log.error("leaderboard weekly refresh failed", exception);
        }
    }
}
