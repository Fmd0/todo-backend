package org.example.todobackend.module.focus.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.infrastructure.redis.RedissonClientProvider;
import org.example.todobackend.module.focus.entity.FocusOutbox;
import org.example.todobackend.module.focus.mapper.FocusOutboxMapper;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 专注 outbox 发布器。使用专属单线程 TaskScheduler 和 Redisson 锁。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.focus.outbox", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class FocusOutboxPublisher {

    private static final String LOCK_KEY = "focus:outbox:publish:lock";
    private static final long LOCK_LEASE_SECONDS = 120L;
    private static final int BATCH_SIZE = 100;
    private static final long SEND_TIMEOUT_SECONDS = 5L;

    private final FocusOutboxMapper focusOutboxMapper;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final RedissonClientProvider redissonClientProvider;
    private final Clock clock;
    private final String topic;

    public FocusOutboxPublisher(FocusOutboxMapper focusOutboxMapper,
                                KafkaTemplate<String, String> kafkaTemplate,
                                ObjectMapper objectMapper,
                                RedissonClientProvider redissonClientProvider,
                                Clock clock,
                                @Value("${app.focus.kafka.topic:focus.settled}") String topic) {
        this.focusOutboxMapper = focusOutboxMapper;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.redissonClientProvider = redissonClientProvider;
        this.clock = clock;
        this.topic = topic;
    }

    @Scheduled(scheduler = "focusOutboxTaskScheduler", fixedDelayString = "1000")
    public void publish() {
        RLock lock = null;
        try {
            RedissonClient client = redissonClientProvider.get();
            lock = client.getLock(LOCK_KEY);
            if (!lock.tryLock(0, LOCK_LEASE_SECONDS, TimeUnit.SECONDS)) {
                return;
            }
            List<FocusOutbox> events = focusOutboxMapper.selectPending(BATCH_SIZE);
            for (FocusOutbox event : events) {
                publishOne(event);
            }
            focusOutboxMapper.deleteSentBefore(now().minusDays(7));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("focus outbox publish interrupted", exception);
        } catch (Exception exception) {
            log.error("focus outbox publish failed", exception);
        } finally {
            unlock(lock);
        }
    }

    private void publishOne(FocusOutbox event) {
        try {
            FocusSettledEvent payload = new FocusSettledEvent(
                    1,
                    event.getEventId(),
                    event.getSessionId(),
                    event.getUserId(),
                    event.getTaskId(),
                    event.getDeltaSeconds(),
                    event.getAccumulatedSeconds(),
                    event.getCause(),
                    event.getSettledAt().toInstant(ZoneOffset.UTC));
            String json = objectMapper.writeValueAsString(payload);
            kafkaTemplate.send(topic, event.getUserId(), json)
                    .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (focusOutboxMapper.markSent(event.getEventId(), now()) != 1) {
                log.warn("focus outbox mark sent affected no rows, eventId={}", event.getEventId());
            }
        } catch (Exception exception) {
            focusOutboxMapper.incrementAttempts(event.getEventId());
            log.error("focus outbox send failed, eventId={}, userId={}",
                    event.getEventId(), event.getUserId(), exception);
            throw new IllegalStateException("focus outbox send failed", exception);
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
    }

    private void unlock(RLock lock) {
        if (lock != null) {
            try {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            } catch (RuntimeException exception) {
                log.warn("focus outbox lock unlock failed", exception);
            }
        }
    }
}
