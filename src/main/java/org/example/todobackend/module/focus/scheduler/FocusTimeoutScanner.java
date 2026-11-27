package org.example.todobackend.module.focus.scheduler;

import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.module.focus.mapper.FocusSessionMapper;
import org.example.todobackend.module.focus.redis.FocusRedisLock;
import org.example.todobackend.module.focus.service.FocusTimeoutService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * 心跳超时扫描任务。
 *
 * <p>每 10 秒尝试获取 Redis 固定锁；获取失败跳过本轮。每条会话独立事务处理，
 * 单条失败不影响其他会话。</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.focus.timeout-scan", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class FocusTimeoutScanner {

    private static final String LOCK_KEY = "focus:timeout:scan";
    private static final Duration LOCK_TTL = Duration.ofSeconds(60);
    private static final int BATCH_SIZE = 100;
    private static final long TIMEOUT_SECONDS = 20L;

    private final FocusSessionMapper focusSessionMapper;
    private final FocusTimeoutService focusTimeoutService;
    private final FocusRedisLock focusRedisLock;
    private final Clock clock;

    public FocusTimeoutScanner(FocusSessionMapper focusSessionMapper,
                               FocusTimeoutService focusTimeoutService,
                               FocusRedisLock focusRedisLock,
                               Clock clock) {
        this.focusSessionMapper = focusSessionMapper;
        this.focusTimeoutService = focusTimeoutService;
        this.focusRedisLock = focusRedisLock;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.focus.timeout-scan.interval-ms:10000}",
            initialDelayString = "${app.focus.timeout-scan.interval-ms:10000}")
    public void scan() {
        String owner = UUID.randomUUID().toString();
        boolean locked = focusRedisLock.tryLock(LOCK_KEY, owner, LOCK_TTL);
        if (!locked) {
            return;
        }
        try {
            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
                    .truncatedTo(ChronoUnit.MILLIS);
            List<String> sessionIds = focusSessionMapper.selectTimedOutSessionIds(
                    now.minusSeconds(TIMEOUT_SECONDS), BATCH_SIZE);
            for (String sessionId : sessionIds) {
                try {
                    focusTimeoutService.pauseIfStale(sessionId, now);
                } catch (Exception exception) {
                    log.warn("focus auto-pause handling failed, sessionId={}", sessionId, exception);
                }
            }
        } catch (Exception exception) {
            log.warn("focus auto-pause scan failed", exception);
        } finally {
            focusRedisLock.unlock(LOCK_KEY, owner);
        }
    }
}
