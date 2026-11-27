package org.example.todobackend.module.leaderboard.scheduler;

import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.module.leaderboard.service.LeaderboardPeriod;
import org.example.todobackend.module.leaderboard.service.LeaderboardRefreshService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 日榜、周榜独立定时触发器。
 *
 * <p>调度线程只负责提交任务；数据库聚合与 Redis 写入在专属线程池中执行。
 * 每个榜单上一轮未完成时跳过本轮。</p>
 */
@Slf4j
@Component
public class LeaderboardRefreshScheduler {

    private final LeaderboardRefreshService refreshService;
    private final TaskExecutor executor;
    private final AtomicBoolean dailyRunning = new AtomicBoolean(false);
    private final AtomicBoolean weeklyRunning = new AtomicBoolean(false);

    public LeaderboardRefreshScheduler(
            LeaderboardRefreshService refreshService,
            @Qualifier("leaderboardExecutor") TaskExecutor executor) {
        this.refreshService = refreshService;
        this.executor = executor;
    }

    @Scheduled(fixedDelayString = "${app.leaderboard.refresh-interval-ms:20000}",
            initialDelayString = "${app.leaderboard.initial-delay-ms:0}")
    public void scheduleDaily() {
        submit(LeaderboardPeriod.DAILY, dailyRunning);
    }

    @Scheduled(fixedDelayString = "${app.leaderboard.refresh-interval-ms:20000}",
            initialDelayString = "${app.leaderboard.initial-delay-ms:0}")
    public void scheduleWeekly() {
        submit(LeaderboardPeriod.WEEKLY, weeklyRunning);
    }

    private void submit(LeaderboardPeriod period, AtomicBoolean running) {
        if (!running.compareAndSet(false, true)) {
            log.debug("leaderboard refresh skipped, previous run still active, period={}", period.value());
            return;
        }
        try {
            executor.execute(() -> run(period, running));
        } catch (TaskRejectedException exception) {
            running.set(false);
            log.warn("leaderboard refresh rejected by executor, period={}", period.value());
        } catch (RuntimeException exception) {
            running.set(false);
            log.warn("leaderboard refresh submit failed, period={}", period.value(), exception);
        }
    }

    private void run(LeaderboardPeriod period, AtomicBoolean running) {
        try {
            if (period == LeaderboardPeriod.DAILY) {
                refreshService.refreshDaily();
            } else {
                refreshService.refreshWeekly();
            }
        } catch (Exception exception) {
            log.error("leaderboard refresh task failed, period={}", period.value(), exception);
        } finally {
            running.set(false);
        }
    }
}
