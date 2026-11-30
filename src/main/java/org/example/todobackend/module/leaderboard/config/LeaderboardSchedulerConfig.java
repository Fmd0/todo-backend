package org.example.todobackend.module.leaderboard.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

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
