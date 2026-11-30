package org.example.todobackend.module.focus.outbox;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class FocusSettledEvent {

    private int schemaVersion;

    private String eventId;

    private String sessionId;

    private String userId;

    private String taskId;

    private int deltaSeconds;

    private int accumulatedSeconds;

    private String cause;

    private Instant settledAt;
}
