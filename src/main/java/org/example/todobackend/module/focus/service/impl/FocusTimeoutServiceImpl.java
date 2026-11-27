package org.example.todobackend.module.focus.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.module.focus.entity.FocusSession;
import org.example.todobackend.module.focus.mapper.FocusSessionMapper;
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

    public FocusTimeoutServiceImpl(FocusSessionMapper focusSessionMapper) {
        this.focusSessionMapper = focusSessionMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean pauseIfStale(String sessionId, LocalDateTime now) {
        FocusSession session = focusSessionMapper.selectByIdForUpdate(sessionId);
        if (session == null
                || !FocusSession.STATUS_RUNNING.equals(session.getStatus())
                || !session.getLastHeartbeatAt().isBefore(now.minusSeconds(TIMEOUT_SECONDS))) {
            return false;
        }

        focusSessionMapper.update(null, Wrappers.<FocusSession>lambdaUpdate()
                .eq(FocusSession::getId, sessionId)
                .eq(FocusSession::getStatus, FocusSession.STATUS_RUNNING)
                .lt(FocusSession::getLastHeartbeatAt, now.minusSeconds(TIMEOUT_SECONDS))
                .set(FocusSession::getStatus, FocusSession.STATUS_PAUSED)
                .set(FocusSession::getPauseStartedAt, now));
        log.info("focus session auto-paused, userId={}, sessionId={}", session.getUserId(), sessionId);
        return true;
    }
}
