package org.example.todobackend.module.focus.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
public class FocusSchedulerConfig {

    private static final int AWAIT_TERMINATION_SECONDS = 30;

    @Bean(name = "focusTimeoutTaskScheduler")
    public ThreadPoolTaskScheduler focusTimeoutTaskScheduler() {
        return scheduler("focus-timeout-");
    }

    @Bean(name = "focusOutboxTaskScheduler")
    public ThreadPoolTaskScheduler focusOutboxTaskScheduler() {
        return scheduler("focus-outbox-");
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
