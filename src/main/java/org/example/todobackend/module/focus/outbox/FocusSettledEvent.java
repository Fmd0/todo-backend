package org.example.todobackend.module.focus.outbox;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/**
 * 发送到 Kafka 的专注结算事件。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record FocusSettledEvent(
        int schemaVersion,
        String eventId,
        String sessionId,
        String userId,
        String taskId,
        int deltaSeconds,
        int accumulatedSeconds,
        String cause,
        Instant settledAt) {
}
