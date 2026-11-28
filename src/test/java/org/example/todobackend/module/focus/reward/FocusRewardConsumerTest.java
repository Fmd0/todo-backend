package org.example.todobackend.module.focus.reward;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class FocusRewardConsumerTest {

    private static final String JSON = """
            {"schemaVersion":1,"eventId":"event-1","sessionId":"session-1",
             "userId":"user-1","taskId":null,"deltaSeconds":10,
             "accumulatedSeconds":100,"cause":"heartbeat",
             "settledAt":"2026-11-27T13:00:00Z"}
            """;

    @Mock
    private FocusRewardConsumerService consumerService;
    @Mock
    private Acknowledgment acknowledgment;

    private FocusRewardConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new FocusRewardConsumer(new ObjectMapper().findAndRegisterModules(), consumerService);
    }

    @Test
    void validEventIsHandledAndAckedAfterServiceReturns() {
        consumer.onMessage(record(JSON), acknowledgment);

        verify(consumerService).handle(any());
        verify(acknowledgment).acknowledge();
    }

    @Test
    void invalidDeltaIsAckedWithoutService() {
        String invalid = JSON.replace("\"deltaSeconds\":10", "\"deltaSeconds\":0");

        consumer.onMessage(record(invalid), acknowledgment);

        verify(consumerService, never()).handle(any());
        verify(acknowledgment).acknowledge();
    }

    @Test
    void serviceFailureDoesNotAck() {
        doThrow(new RuntimeException("db down")).when(consumerService).handle(any());

        consumer.onMessage(record(JSON), acknowledgment);

        verify(consumerService).handle(any());
        verify(acknowledgment, never()).acknowledge();
    }

    @Test
    void malformedJsonIsAckedWithoutService() {
        consumer.onMessage(record("{not-json"), acknowledgment);

        verify(consumerService, never()).handle(any());
        verify(acknowledgment).acknowledge();
    }

    private ConsumerRecord<String, String> record(String value) {
        return new ConsumerRecord<>("focus.settled", 0, 0L, "user-1", value);
    }
}
