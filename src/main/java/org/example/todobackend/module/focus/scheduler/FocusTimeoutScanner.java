package org.example.todobackend.module.focus.scheduler;

import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.example.todobackend.module.focus.mapper.FocusSessionMapper;
import org.example.todobackend.module.focus.service.FocusTimeoutService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.focus.timeout-scan", name = "enabled", havingValue = "true", matchIfMissing = true)
public class FocusTimeoutScanner {

    private static final int BATCH_SIZE = 100;

    private static final long TIMEOUT_SECONDS = 20L;

    private final FocusSessionMapper focusSessionMapper;

    private final FocusTimeoutService focusTimeoutService;

    private final Clock clock;

    public FocusTimeoutScanner(FocusSessionMapper focusSessionMapper, FocusTimeoutService focusTimeoutService,
                               Clock clock) {
        this.focusSessionMapper = focusSessionMapper;
        this.focusTimeoutService = focusTimeoutService;
        this.clock = clock;
    }

    @Scheduled(scheduler = "focusTimeoutTaskScheduler", fixedDelayString = "${app.focus.timeout-scan.interval-ms:10000}", initialDelayString = "${app.focus.timeout-scan.interval-ms:10000}")
    @SchedulerLock(name = "focus-timeout-scan", lockAtMostFor = "PT2M", lockAtLeastFor = "PT5S")
    public void scan() {
        try {
            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
            List<String> sessionIds = focusSessionMapper.selectTimedOutSessionIds(now.minusSeconds(TIMEOUT_SECONDS),
                                                                                  BATCH_SIZE);
            for (String sessionId : sessionIds) {
                try {
                    focusTimeoutService.pauseIfStale(sessionId, now);
                } catch (Exception exception) {
                    log.warn("focus auto-pause handling failed, sessionId={}", sessionId, exception);
                }
            }
        } catch (Exception exception) {
            log.warn("focus auto-pause scan failed", exception);
        }
    }
}
