package org.example.todobackend.module.focus.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.todobackend.infrastructure.redis.RedissonClientProvider;
import org.example.todobackend.module.focus.entity.FocusOutbox;
import org.example.todobackend.module.focus.mapper.FocusOutboxMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings("unchecked")
class FocusOutboxPublisherTest {

    private static final String USER_ID = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 27, 14, 0);

    @Mock
    private FocusOutboxMapper focusOutboxMapper;
    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;
    @Mock
    private RedissonClientProvider redissonClientProvider;
    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RLock lock;

    private FocusOutboxPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new FocusOutboxPublisher(focusOutboxMapper, kafkaTemplate,
                new ObjectMapper().findAndRegisterModules(), redissonClientProvider,
                Clock.fixed(Instant.parse("2026-11-27T14:00:00Z"), ZoneOffset.UTC),
                "focus.settled");
    }

    @Test
    void sendsPendingEventsAndMarksThemSent() throws Exception {
        FocusOutbox first = event("event-1", "session-1", 10);
        FocusOutbox second = event("event-2", "session-2", 20);
        when(redissonClientProvider.get()).thenReturn(redissonClient);
        when(redissonClient.getLock("focus:outbox:publish:lock")).thenReturn(lock);
        when(lock.tryLock(0, 120, TimeUnit.SECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        when(focusOutboxMapper.selectPending(100)).thenReturn(List.of(first, second));
        CompletableFuture<SendResult<String, String>> sent =
                CompletableFuture.completedFuture(null);
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenReturn(sent);
        when(focusOutboxMapper.markSent(anyString(), any(LocalDateTime.class))).thenReturn(1);

        publisher.publish();

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> valueCaptor = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate, times(2)).send(anyString(), keyCaptor.capture(), valueCaptor.capture());
        assertThat(keyCaptor.getAllValues()).containsExactly(USER_ID, USER_ID);
        assertThat(valueCaptor.getAllValues().get(0)).contains("\"schemaVersion\":1")
                .contains("\"eventId\":\"event-1\"")
                .contains("\"deltaSeconds\":10");
        verify(focusOutboxMapper, times(2)).markSent(anyString(), any(LocalDateTime.class));
        verify(lock).unlock();
    }

    @Test
    void failedSendIncrementsAttemptsAndStopsBatch() throws Exception {
        FocusOutbox first = event("event-1", "session-1", 10);
        FocusOutbox second = event("event-2", "session-2", 20);
        when(redissonClientProvider.get()).thenReturn(redissonClient);
        when(redissonClient.getLock("focus:outbox:publish:lock")).thenReturn(lock);
        when(lock.tryLock(0, 120, TimeUnit.SECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        when(focusOutboxMapper.selectPending(100)).thenReturn(List.of(first, second));
        CompletableFuture<SendResult<String, String>> failed =
                CompletableFuture.failedFuture(new RuntimeException("kafka down"));
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenReturn(failed);
        when(focusOutboxMapper.incrementAttempts("event-1")).thenReturn(1);

        publisher.publish();

        verify(kafkaTemplate, times(1)).send(anyString(), anyString(), anyString());
        verify(focusOutboxMapper).incrementAttempts("event-1");
        verify(focusOutboxMapper, never()).incrementAttempts("event-2");
        verify(lock).unlock();
    }

    @Test
    void busyLockSkipsScan() throws Exception {
        when(redissonClientProvider.get()).thenReturn(redissonClient);
        when(redissonClient.getLock("focus:outbox:publish:lock")).thenReturn(lock);
        when(lock.tryLock(0, 120, TimeUnit.SECONDS)).thenReturn(false);

        publisher.publish();

        verify(focusOutboxMapper, never()).selectPending(any(Integer.class));
        verify(kafkaTemplate, never()).send(anyString(), anyString(), anyString());
        verify(lock, never()).unlock();
    }

    private FocusOutbox event(String eventId, String sessionId, int delta) {
        FocusOutbox event = new FocusOutbox();
        event.setEventId(eventId);
        event.setUserId(USER_ID);
        event.setSessionId(sessionId);
        event.setTaskId(null);
        event.setDeltaSeconds(delta);
        event.setAccumulatedSeconds(600);
        event.setCause("heartbeat");
        event.setSettledAt(NOW);
        event.setStatus("pending");
        event.setCreatedAt(NOW);
        return event;
    }
}
