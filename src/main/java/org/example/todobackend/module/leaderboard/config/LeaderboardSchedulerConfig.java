package org.example.todobackend.module.leaderboard.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 排行榜日榜、周榜各自的专属调度线程池。
 *
 * <p>两个 TaskScheduler 都是单线程，日榜聚合不会阻塞周榜；关闭应用时等待当前刷新结束。
 * 线程池只由对应 {@code @Scheduled(scheduler = ...)} 使用。</p>
 */
@Configuration
public class LeaderboardSchedulerConfig {

    private static final int AWAIT_TERMINATION_SECONDS = 30;

    @Bean(name = "leaderboardDailyTaskScheduler")
    public ThreadPoolTaskScheduler leaderboardDailyTaskScheduler() {
        return scheduler("leaderboard-daily-");
    }

    @Bean(name = "leaderboardWeeklyTaskScheduler")
    public ThreadPoolTaskScheduler leaderboardWeeklyTaskScheduler() {
        return scheduler("leaderboard-weekly-");
    }

    private ThreadPoolTaskScheduler scheduler(String threadNamePrefix) {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix(threadNamePrefix);
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(AWAIT_TERMINATION_SECONDS);
        return scheduler;
    }
}
