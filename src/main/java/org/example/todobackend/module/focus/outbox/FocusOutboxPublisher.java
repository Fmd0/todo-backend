package org.example.todobackend.module.focus.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.example.todobackend.module.focus.entity.FocusOutbox;
import org.example.todobackend.module.focus.mapper.FocusOutboxMapper;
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
 * 专注 outbox 发布器。使用专属单线程 TaskScheduler 和 ShedLock 保证多实例同一时刻只有一个发布在跑。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.focus.outbox", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class FocusOutboxPublisher {

    private static final int BATCH_SIZE = 100;
    private static final long SEND_TIMEOUT_SECONDS = 5L;

    private final FocusOutboxMapper focusOutboxMapper;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final String topic;

    public FocusOutboxPublisher(FocusOutboxMapper focusOutboxMapper,
                                KafkaTemplate<String, String> kafkaTemplate,
                                ObjectMapper objectMapper,
                                Clock clock,
                                @Value("${app.focus.kafka.topic:focus.settled}") String topic) {
        this.focusOutboxMapper = focusOutboxMapper;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.topic = topic;
    }

    @Scheduled(scheduler = "focusOutboxTaskScheduler", fixedDelayString = "1000")
    @SchedulerLock(name = "focus-outbox-publish", lockAtMostFor = "PT10M")
    public void publish() {
        try {
            List<FocusOutbox> events = focusOutboxMapper.selectPending(BATCH_SIZE);
            for (FocusOutbox event : events) {
                publishOne(event);
            }
            focusOutboxMapper.deleteSentBefore(now().minusDays(7));
        } catch (Exception exception) {
            log.error("focus outbox publish failed", exception);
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
}
