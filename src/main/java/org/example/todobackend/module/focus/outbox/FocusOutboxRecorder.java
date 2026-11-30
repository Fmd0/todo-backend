package org.example.todobackend.module.focus.outbox;

import org.example.todobackend.module.focus.entity.FocusOutbox;
import org.example.todobackend.module.focus.entity.FocusSession;
import org.example.todobackend.module.focus.mapper.FocusOutboxMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Component
public class FocusOutboxRecorder {

    private final FocusOutboxMapper focusOutboxMapper;

    public FocusOutboxRecorder(FocusOutboxMapper focusOutboxMapper) {
        this.focusOutboxMapper = focusOutboxMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void applyDelta(FocusSession session, long delta, LocalDateTime now, FocusOutboxCause cause) {
        // 只有正增量写事件；插入失败会让整个结算事务回滚。
        if (delta > 0) {
            session.setAccumulatedSeconds((int) ((long) session.getAccumulatedSeconds() + delta));
            session.setLastResumeAt(session.getLastResumeAt().plusSeconds(delta));
            FocusOutbox event = new FocusOutbox();
            event.setEventId(UUID.randomUUID().toString());
            event.setUserId(session.getUserId());
            event.setSessionId(session.getId());
            event.setTaskId(session.getTaskId());
            event.setDeltaSeconds((int) delta);
            event.setAccumulatedSeconds(session.getAccumulatedSeconds());
            event.setCause(cause.value());
            event.setSettledAt(now);
            event.setStatus(FocusOutbox.STATUS_PENDING);
            event.setAttempts(0);
            event.setCreatedAt(now);
            event.setSentAt(null);
            if (focusOutboxMapper.insert(event) != 1) {
                throw new IllegalStateException("focus outbox insert failed");
            }
        }
        session.setLastHeartbeatAt(now);
    }
}
