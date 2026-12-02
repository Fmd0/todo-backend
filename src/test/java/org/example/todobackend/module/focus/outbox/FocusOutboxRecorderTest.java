package org.example.todobackend.module.focus.outbox;

import org.example.todobackend.module.focus.entity.FocusOutbox;
import org.example.todobackend.module.focus.entity.FocusSession;
import org.example.todobackend.module.focus.mapper.FocusOutboxMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FocusOutboxRecorderTest {

    private static final String USER_ID = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";
    private static final String SESSION_ID = "b1c2d3e4-f5a6-4b7c-8d9e-0f1a2b3c4d5e";
    private static final String TASK_ID = "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 27, 14, 0);

    @Mock
    private FocusOutboxMapper focusOutboxMapper;

    @Test
    void positiveDeltaWritesOutboxWithoutTouchingSession() {
        when(focusOutboxMapper.insert(any(FocusOutbox.class))).thenReturn(1);
        FocusOutboxRecorder recorder = new FocusOutboxRecorder(focusOutboxMapper);
        FocusSession session = session(30, NOW.minusSeconds(70));
        LocalDateTime lastHeartbeatAt = session.getLastHeartbeatAt();

        recorder.record(session, 30, NOW, FocusOutboxCause.HEARTBEAT);

        assertThat(session.getAccumulatedSeconds()).isEqualTo(30);
        assertThat(session.getLastResumeAt()).isEqualTo(NOW.minusSeconds(70));
        assertThat(session.getLastHeartbeatAt()).isEqualTo(lastHeartbeatAt);
        ArgumentCaptor<FocusOutbox> captor = ArgumentCaptor.forClass(FocusOutbox.class);
        verify(focusOutboxMapper).insert(captor.capture());
        FocusOutbox event = captor.getValue();
        assertThat(event.getEventId()).isNotBlank();
        assertThat(event.getUserId()).isEqualTo(USER_ID);
        assertThat(event.getSessionId()).isEqualTo(SESSION_ID);
        assertThat(event.getTaskId()).isEqualTo(TASK_ID);
        assertThat(event.getDeltaSeconds()).isEqualTo(30);
        assertThat(event.getAccumulatedSeconds()).isEqualTo(30);
        assertThat(event.getCause()).isEqualTo("heartbeat");
        assertThat(event.getSettledAt()).isEqualTo(NOW);
        assertThat(event.getStatus()).isEqualTo("pending");
        assertThat(event.getAttempts()).isZero();
    }

    @Test
    void zeroDeltaDoesNotWriteOutbox() {
        FocusOutboxRecorder recorder = new FocusOutboxRecorder(focusOutboxMapper);
        FocusSession session = session(100, NOW.minusSeconds(100));
        LocalDateTime lastHeartbeatAt = session.getLastHeartbeatAt();

        recorder.record(session, 0, NOW, FocusOutboxCause.PAUSE);

        assertThat(session.getAccumulatedSeconds()).isEqualTo(100);
        assertThat(session.getLastHeartbeatAt()).isEqualTo(lastHeartbeatAt);
        verify(focusOutboxMapper, never()).insert(any(FocusOutbox.class));
    }

    @Test
    void outboxInsertFailurePropagates() {
        when(focusOutboxMapper.insert(any(FocusOutbox.class))).thenReturn(0);
        FocusOutboxRecorder recorder = new FocusOutboxRecorder(focusOutboxMapper);

        assertThatThrownBy(() -> recorder.record(
                session(10, NOW.minusSeconds(10)), 10, NOW, FocusOutboxCause.COMPLETE))
                .isInstanceOf(IllegalStateException.class);
    }

    private FocusSession session(int accumulated, LocalDateTime lastResume) {
        FocusSession session = new FocusSession();
        session.setId(SESSION_ID);
        session.setUserId(USER_ID);
        session.setTaskId(TASK_ID);
        session.setStatus(FocusSession.STATUS_RUNNING);
        session.setPlannedSeconds(600);
        session.setAccumulatedSeconds(accumulated);
        session.setStartedAt(lastResume.minusSeconds(100));
        session.setLastResumeAt(lastResume);
        session.setLastHeartbeatAt(lastResume);
        return session;
    }
}
