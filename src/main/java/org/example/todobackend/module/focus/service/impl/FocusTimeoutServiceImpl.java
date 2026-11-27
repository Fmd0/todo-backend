package org.example.todobackend.module.focus.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.module.focus.entity.FocusSession;
import org.example.todobackend.module.focus.mapper.FocusSessionMapper;
import org.example.todobackend.module.focus.mapper.UserActiveFocusMapper;
import org.example.todobackend.module.focus.service.FocusTimeoutService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 超时扫描的单会话事务处理。
 */
@Slf4j
@Service
public class FocusTimeoutServiceImpl implements FocusTimeoutService {

    private static final long TIMEOUT_SECONDS = 20L;

    private final FocusSessionMapper focusSessionMapper;
    private final UserActiveFocusMapper userActiveFocusMapper;

    public FocusTimeoutServiceImpl(FocusSessionMapper focusSessionMapper,
                                   UserActiveFocusMapper userActiveFocusMapper) {
        this.focusSessionMapper = focusSessionMapper;
        this.userActiveFocusMapper = userActiveFocusMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean timeoutIfStale(String sessionId, LocalDateTime now) {
        FocusSession session = focusSessionMapper.selectByIdForUpdate(sessionId);
        if (session == null
                || !FocusSession.STATUS_RUNNING.equals(session.getStatus())
                || !session.getLastHeartbeatAt().isBefore(now.minusSeconds(TIMEOUT_SECONDS))) {
            return false;
        }

        focusSessionMapper.update(null, Wrappers.<FocusSession>lambdaUpdate()
                .eq(FocusSession::getId, sessionId)
                .eq(FocusSession::getStatus, FocusSession.STATUS_RUNNING)
                .set(FocusSession::getStatus, FocusSession.STATUS_TIMEOUT)
                .set(FocusSession::getEndReason, FocusSession.REASON_HEARTBEAT_TIMEOUT)
                .set(FocusSession::getEndedAt, now)
                .set(FocusSession::getPauseStartedAt, null));
        userActiveFocusMapper.deleteByUserAndSession(session.getUserId(), sessionId);
        log.info("focus session timed out, userId={}, sessionId={}", session.getUserId(), sessionId);
        return true;
    }
}
