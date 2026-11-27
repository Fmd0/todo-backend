package org.example.todobackend.module.focus.service.impl;

import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.focus.dto.FocusSessionResponse;
import org.example.todobackend.module.focus.entity.FocusSession;
import org.example.todobackend.module.task.dto.FocusTaskInfo;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 专注会话的纯状态/时间/响应辅助函数。
 */
final class FocusSessionUtils {

    private static final String SESSION_NOT_FOUND_MESSAGE = "专注会话不存在";

    private FocusSessionUtils() {
    }

    static boolean isRunning(FocusSession session) {
        return FocusSession.STATUS_RUNNING.equals(session.getStatus());
    }

    static boolean isPaused(FocusSession session) {
        return FocusSession.STATUS_PAUSED.equals(session.getStatus());
    }

    static boolean isTerminal(FocusSession session) {
        return FocusSession.STATUS_COMPLETED.equals(session.getStatus())
                || FocusSession.STATUS_TERMINATED.equals(session.getStatus())
                || FocusSession.STATUS_TIMEOUT.equals(session.getStatus());
    }

    static boolean taskMissing(FocusSession session, Optional<FocusTaskInfo> taskInfo) {
        return session.getTaskId() != null && taskInfo.isEmpty();
    }

    static boolean taskCompleted(Optional<FocusTaskInfo> taskInfo) {
        return taskInfo.map(FocusTaskInfo::completed).orElse(false);
    }

    static long calculateDelta(FocusSession session, LocalDateTime now) {
        if (!isRunning(session)) {
            return 0L;
        }
        long elapsed = Duration.between(session.getLastResumeAt(), now).getSeconds();
        if (elapsed <= 0) {
            return 0L;
        }
        long remaining = (long) session.getPlannedSeconds() - session.getAccumulatedSeconds();
        return Math.max(0L, Math.min(elapsed, remaining));
    }

    static void endSession(FocusSession session, String status, String reason, LocalDateTime now) {
        session.setStatus(status);
        session.setEndReason(reason);
        session.setEndedAt(now);
        session.setPauseStartedAt(null);
    }

    static void terminateTaskDeleted(FocusSession session, LocalDateTime now) {
        endSession(session, FocusSession.STATUS_TERMINATED, FocusSession.REASON_TASK_DELETED, now);
    }

    static FocusSessionResponse response(FocusSession session, boolean taskCompleted, LocalDateTime now) {
        return new FocusSessionResponse(
                session.getId(),
                session.getTaskId(),
                session.getStatus(),
                session.getPlannedSeconds(),
                session.getAccumulatedSeconds(),
                taskCompleted,
                toInstant(session.getStartedAt()),
                session.getEndedAt() == null ? null : toInstant(session.getEndedAt()),
                session.getEndReason(),
                toInstant(now));
    }

    static BusinessException sessionNotFound() {
        return new BusinessException(ErrorCode.FOCUS_SESSION_NOT_FOUND, SESSION_NOT_FOUND_MESSAGE);
    }

    static BusinessException taskNotFound() {
        return new BusinessException(ErrorCode.TASK_NOT_FOUND, "任务不存在");
    }

    static BusinessException taskAlreadyCompleted() {
        return new BusinessException(ErrorCode.TASK_ALREADY_COMPLETED,
                ErrorCode.TASK_ALREADY_COMPLETED.message());
    }

    static BusinessException validation(String field, String message) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(field, message);
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, fields);
    }

    private static Instant toInstant(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
