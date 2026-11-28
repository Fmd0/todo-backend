package org.example.todobackend.module.focus.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.focus.dto.ActiveFocusResponse;
import org.example.todobackend.module.focus.dto.FocusSessionResponse;
import org.example.todobackend.module.focus.dto.FocusStartRequest;
import org.example.todobackend.module.focus.entity.FocusSession;
import org.example.todobackend.module.focus.entity.UserActiveFocus;
import org.example.todobackend.module.focus.mapper.FocusSessionMapper;
import org.example.todobackend.module.focus.mapper.UserActiveFocusMapper;
import org.example.todobackend.module.focus.outbox.FocusOutboxCause;
import org.example.todobackend.module.focus.outbox.FocusOutboxRecorder;
import org.example.todobackend.module.focus.service.FocusService;
import org.example.todobackend.module.task.dto.FocusTaskInfo;
import org.example.todobackend.module.task.dto.FocusTaskSummary;
import org.example.todobackend.module.task.service.TaskService;
import org.example.todobackend.module.user.service.UserService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static org.example.todobackend.module.focus.service.impl.FocusSessionUtils.*;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

/**
 * 专注模式业务实现。
 *
 * <p>锁顺序固定为：用户行 → 会话行 → 任务行 → 活跃指针行。
 * 结算只使用服务端时间；任务更新通过 TaskService 在同一事务内完成。</p>
 */
@Slf4j
@Service
public class FocusServiceImpl implements FocusService {

    private static final String UNAUTHORIZED_MESSAGE = "登录已失效，请重新登录";
    private static final int FREE_MIN_SECONDS = 60;
    private static final int FREE_MAX_SECONDS = 3600;
    private static final int COMPLETE_TOLERANCE_SECONDS = 2;

    private final FocusSessionMapper focusSessionMapper;
    private final UserActiveFocusMapper userActiveFocusMapper;
    private final TaskService taskService;
    private final UserService userService;
    private final FocusOutboxRecorder outboxRecorder;
    private final Clock clock;

    public FocusServiceImpl(FocusSessionMapper focusSessionMapper,
                            UserActiveFocusMapper userActiveFocusMapper,
                            TaskService taskService,
                            UserService userService,
                            FocusOutboxRecorder outboxRecorder,
                            Clock clock) {
        this.focusSessionMapper = focusSessionMapper;
        this.userActiveFocusMapper = userActiveFocusMapper;
        this.taskService = taskService;
        this.userService = userService;
        this.outboxRecorder = outboxRecorder;
        this.clock = clock;
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FocusSessionResponse start(String userId, FocusStartRequest request) {
        userService.lockUser(userId);
        LocalDateTime now = now();
        StartValues values = validateStart(request);

        UserActiveFocus pointer = userActiveFocusMapper.selectById(userId);
        if (pointer != null) {
            processOldSession(userId, pointer, now);
        }

        if (values.taskId() != null) {
            // 只读校验新任务，避免在持有旧会话任务锁的事务里再锁另一个任务。
            FocusTaskInfo taskInfo = taskService.findFocusTask(userId, values.taskId())
                    .orElseThrow(FocusSessionUtils::taskNotFound);
            if (taskInfo.completed()) {
                throw taskAlreadyCompleted();
            }
            long remaining = (long) taskInfo.durationMinutes() * 60L - taskInfo.focusedSeconds();
            if (remaining <= 0) {
                throw taskAlreadyCompleted();
            }
            if (values.plannedSeconds() > remaining) {
                throw validation("plannedSeconds", "计划时长不能超过任务剩余时长");
            }
        }

        if (pointer != null) {
            // 旧指针在旧会话/任务之后、插入新指针之前删除；删除始终带旧 session_id 条件。
            userActiveFocusMapper.deleteByUserAndSession(userId, pointer.getSessionId());
        }

        FocusSession session = new FocusSession();
        session.setId(UUID.randomUUID().toString());
        session.setUserId(userId);
        session.setTaskId(values.taskId());
        session.setStatus(FocusSession.STATUS_RUNNING);
        session.setPlannedSeconds(values.plannedSeconds());
        session.setAccumulatedSeconds(0);
        session.setStartedAt(now);
        session.setLastResumeAt(now);
        session.setLastHeartbeatAt(now);
        session.setPauseStartedAt(null);
        session.setEndedAt(null);
        session.setEndReason(null);
        focusSessionMapper.insert(session);

        UserActiveFocus newPointer = new UserActiveFocus();
        newPointer.setUserId(userId);
        newPointer.setSessionId(session.getId());
        newPointer.setUpdatedAt(now);
        try {
            userActiveFocusMapper.insert(newPointer);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ErrorCode.FOCUS_SESSION_CONFLICT,
                    ErrorCode.FOCUS_SESSION_CONFLICT.message());
        }

        log.info("focus session started, userId={}, sessionId={}, taskId={}",
                userId, session.getId(), values.taskId());
        return response(session, false, now);
    }
    @Override
    @Transactional(readOnly = true)
    public ActiveFocusResponse getActive(String userId) {
        requireUser(userId);
        LocalDateTime now = now();
        UserActiveFocus pointer = userActiveFocusMapper.selectById(userId);
        if (pointer == null) {
            return new ActiveFocusResponse(null, null);
        }
        FocusSession session = focusSessionMapper.selectById(pointer.getSessionId());
        if (session == null || !userId.equals(session.getUserId())
                || (!isRunning(session) && !isPaused(session))) {
            return new ActiveFocusResponse(null, null);
        }

        FocusTaskSummary task = null;
        if (session.getTaskId() != null) {
            task = taskService.findFocusTaskSummary(userId, session.getTaskId()).orElse(null);
        }
        boolean taskCompleted = task != null && task.completed();
        return new ActiveFocusResponse(response(session, taskCompleted, now), task);
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FocusSessionResponse heartbeat(String userId, String sessionId) {
        requireUser(userId);
        LocalDateTime now = now();
        FocusSession session = lockSession(userId, sessionId);
        if (isTerminal(session)) {
            deletePointer(session);
            return response(session, resolveTaskCompleted(session), now);
        }

        Optional<FocusTaskInfo> taskInfo = checkTask(session, userId, now);
        if (taskMissing(session, taskInfo)) {
            if (isRunning(session)) {
                outboxRecorder.applyDelta(session, calculateDelta(session, now), now,
                        FocusOutboxCause.TASK_DELETED);
            }
            terminateTaskDeleted(session, now);
            persistAndDeletePointer(session);
            return response(session, false, now);
        }

        if (isPaused(session)) {
            return response(session, taskCompleted(taskInfo), now);
        }

        long delta = calculateDelta(session, now);
        Optional<FocusTaskInfo> settled = settleTask(session, userId, delta, now, taskInfo);
        if (taskMissing(session, settled)) {
            outboxRecorder.applyDelta(session, delta, now, FocusOutboxCause.TASK_DELETED);
            terminateTaskDeleted(session, now);
            persistAndDeletePointer(session);
            return response(session, false, now);
        }
        outboxRecorder.applyDelta(session, delta, now, FocusOutboxCause.HEARTBEAT);
        if (session.getAccumulatedSeconds() >= session.getPlannedSeconds()) {
            endSession(session, FocusSession.STATUS_COMPLETED, FocusSession.REASON_NORMAL, now);
            persistAndDeletePointer(session);
        } else {
            updateSession(session);
        }
        return response(session, taskCompleted(settled), now);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FocusSessionResponse pause(String userId, String sessionId) {
        requireUser(userId);
        LocalDateTime now = now();
        FocusSession session = lockSession(userId, sessionId);
        if (isTerminal(session)) {
            deletePointer(session);
            return response(session, resolveTaskCompleted(session), now);
        }

        Optional<FocusTaskInfo> taskInfo = checkTask(session, userId, now);
        if (taskMissing(session, taskInfo)) {
            if (isRunning(session)) {
                outboxRecorder.applyDelta(session, calculateDelta(session, now), now,
                        FocusOutboxCause.TASK_DELETED);
            }
            terminateTaskDeleted(session, now);
            persistAndDeletePointer(session);
            return response(session, false, now);
        }
        if (isPaused(session)) {
            return response(session, taskCompleted(taskInfo), now);
        }

        long delta = calculateDelta(session, now);
        Optional<FocusTaskInfo> settled = settleTask(session, userId, delta, now, taskInfo);
        if (taskMissing(session, settled)) {
            outboxRecorder.applyDelta(session, delta, now, FocusOutboxCause.TASK_DELETED);
            terminateTaskDeleted(session, now);
            persistAndDeletePointer(session);
            return response(session, false, now);
        }
        outboxRecorder.applyDelta(session, delta, now, FocusOutboxCause.PAUSE);
        if (session.getAccumulatedSeconds() >= session.getPlannedSeconds()) {
            endSession(session, FocusSession.STATUS_COMPLETED, FocusSession.REASON_NORMAL, now);
            persistAndDeletePointer(session);
        } else {
            session.setStatus(FocusSession.STATUS_PAUSED);
            session.setPauseStartedAt(now);
            updateSession(session);
        }
        return response(session, taskCompleted(settled), now);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FocusSessionResponse resume(String userId, String sessionId) {
        requireUser(userId);
        LocalDateTime now = now();
        FocusSession session = lockSession(userId, sessionId);
        if (isTerminal(session)) {
            deletePointer(session);
            return response(session, resolveTaskCompleted(session), now);
        }

        Optional<FocusTaskInfo> taskInfo = checkTask(session, userId, now);
        if (taskMissing(session, taskInfo)) {
            if (isRunning(session)) {
                outboxRecorder.applyDelta(session, calculateDelta(session, now), now,
                        FocusOutboxCause.TASK_DELETED);
            }
            terminateTaskDeleted(session, now);
            persistAndDeletePointer(session);
            return response(session, false, now);
        }
        if (isPaused(session)) {
            session.setStatus(FocusSession.STATUS_RUNNING);
            session.setLastResumeAt(now);
            session.setLastHeartbeatAt(now);
            session.setPauseStartedAt(null);
            updateSession(session);
        }
        return response(session, taskCompleted(taskInfo), now);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FocusSessionResponse terminate(String userId, String sessionId) {
        requireUser(userId);
        LocalDateTime now = now();
        FocusSession session = lockSession(userId, sessionId);
        if (isTerminal(session)) {
            deletePointer(session);
            return response(session, resolveTaskCompleted(session), now);
        }

        Optional<FocusTaskInfo> taskInfo = checkTask(session, userId, now);
        if (taskMissing(session, taskInfo)) {
            if (isRunning(session)) {
                outboxRecorder.applyDelta(session, calculateDelta(session, now), now,
                        FocusOutboxCause.TASK_DELETED);
            }
            terminateTaskDeleted(session, now);
            persistAndDeletePointer(session);
            return response(session, false, now);
        }

        long delta = isRunning(session) ? calculateDelta(session, now) : 0;
        Optional<FocusTaskInfo> settled = settleTask(session, userId, delta, now, taskInfo);
        if (taskMissing(session, settled)) {
            if (isRunning(session)) {
                outboxRecorder.applyDelta(session, delta, now, FocusOutboxCause.TASK_DELETED);
            }
            terminateTaskDeleted(session, now);
            persistAndDeletePointer(session);
            return response(session, false, now);
        }
        if (isRunning(session)) {
            outboxRecorder.applyDelta(session, delta, now, FocusOutboxCause.TERMINATE);
        }
        endSession(session, FocusSession.STATUS_TERMINATED, FocusSession.REASON_USER_TERMINATED, now);
        persistAndDeletePointer(session);
        return response(session, taskCompleted(settled), now);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FocusSessionResponse complete(String userId, String sessionId) {
        requireUser(userId);
        LocalDateTime now = now();
        FocusSession session = lockSession(userId, sessionId);
        if (isTerminal(session)) {
            deletePointer(session);
            return response(session, resolveTaskCompleted(session), now);
        }

        Optional<FocusTaskInfo> taskInfo = checkTask(session, userId, now);
        if (taskMissing(session, taskInfo)) {
            if (isRunning(session)) {
                outboxRecorder.applyDelta(session, calculateDelta(session, now), now,
                        FocusOutboxCause.TASK_DELETED);
            }
            terminateTaskDeleted(session, now);
            persistAndDeletePointer(session);
            return response(session, false, now);
        }
        if (isPaused(session)) {
            throw new BusinessException(ErrorCode.FOCUS_NOT_RUNNING, ErrorCode.FOCUS_NOT_RUNNING.message());
        }

        long delta = calculateDelta(session, now);
        int requiredAccumulated = Math.max(1, session.getPlannedSeconds() - COMPLETE_TOLERANCE_SECONDS);
        if ((long) session.getAccumulatedSeconds() + delta < requiredAccumulated) {
            throw new BusinessException(ErrorCode.FOCUS_NOT_COMPLETE, ErrorCode.FOCUS_NOT_COMPLETE.message());
        }

        Optional<FocusTaskInfo> settled = settleTask(session, userId, delta, now, taskInfo);
        if (taskMissing(session, settled)) {
            outboxRecorder.applyDelta(session, delta, now, FocusOutboxCause.TASK_DELETED);
            terminateTaskDeleted(session, now);
            persistAndDeletePointer(session);
            return response(session, false, now);
        }
        outboxRecorder.applyDelta(session, delta, now, FocusOutboxCause.COMPLETE);
        endSession(session, FocusSession.STATUS_COMPLETED, FocusSession.REASON_NORMAL, now);
        persistAndDeletePointer(session);
        return response(session, taskCompleted(settled), now);
    }
    private void processOldSession(String userId, UserActiveFocus pointer, LocalDateTime now) {
        FocusSession old = focusSessionMapper.selectByIdForUpdate(pointer.getSessionId());
        if (old == null || !userId.equals(old.getUserId()) || isTerminal(old)) {
            return;
        }

        boolean taskMissing = false;
        Optional<FocusTaskInfo> taskInfo = Optional.empty();
        if (old.getTaskId() != null) {
            taskInfo = taskService.settleFocus(userId, old.getTaskId(), 0, now);
            taskMissing = taskInfo.isEmpty();
        }

        long delta = isRunning(old) ? calculateDelta(old, now) : 0;
        if (!taskMissing && old.getTaskId() != null) {
            Optional<FocusTaskInfo> settled = settleTask(old, userId, delta, now, taskInfo);
            taskMissing = settled.isEmpty();
        }
        if (isRunning(old)) {
            outboxRecorder.applyDelta(old, delta, now,
                    taskMissing ? FocusOutboxCause.TASK_DELETED : FocusOutboxCause.START_REPLACED);
        }

        if (taskMissing) {
            endSession(old, FocusSession.STATUS_TERMINATED, FocusSession.REASON_TASK_DELETED, now);
        } else if (isRunning(old) && old.getAccumulatedSeconds() >= old.getPlannedSeconds()) {
            endSession(old, FocusSession.STATUS_COMPLETED, FocusSession.REASON_NORMAL, now);
        } else {
            endSession(old, FocusSession.STATUS_TERMINATED, FocusSession.REASON_NEW_SESSION, now);
        }
        updateSession(old);
        log.info("old focus session ended by new start, userId={}, sessionId={}, status={}, reason={}",
                userId, old.getId(), old.getStatus(), old.getEndReason());
    }
    private StartValues validateStart(FocusStartRequest request) {
        String taskId = request == null ? null : request.taskId();
        if (taskId != null) {
            if (taskId.isBlank()) {
                throw validation("taskId", "任务 ID 不合法");
            }
            try {
                UUID uuid = UUID.fromString(taskId);
                if (uuid.version() != 4) {
                    throw validation("taskId", "任务 ID 不合法");
                }
            } catch (IllegalArgumentException exception) {
                throw validation("taskId", "任务 ID 不合法");
            }
        }

        Integer plannedInput = request == null ? null : request.plannedSeconds();
        if (plannedInput == null) {
            throw validation("plannedSeconds", "请输入计划时长");
        }
        if (plannedInput <= 0) {
            throw validation("plannedSeconds", "计划时长必须大于 0");
        }
        if (taskId == null && (plannedInput < FREE_MIN_SECONDS || plannedInput > FREE_MAX_SECONDS)) {
            throw validation("plannedSeconds", "自由专注时长必须在 60 到 3600 秒之间");
        }
        return new StartValues(taskId, plannedInput);
    }

    private FocusSession lockSession(String userId, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw sessionNotFound();
        }
        FocusSession session = focusSessionMapper.selectByIdForUpdate(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            throw sessionNotFound();
        }
        return session;
    }

    private Optional<FocusTaskInfo> checkTask(FocusSession session, String userId, LocalDateTime now) {
        if (session.getTaskId() == null) {
            return Optional.empty();
        }
        return taskService.settleFocus(userId, session.getTaskId(), 0, now);
    }

    private Optional<FocusTaskInfo> settleTask(FocusSession session,
                                               String userId,
                                               long delta,
                                               LocalDateTime now,
                                               Optional<FocusTaskInfo> checked) {
        if (session.getTaskId() == null) {
            return Optional.empty();
        }
        if (delta == 0) {
            return checked;
        }
        return taskService.settleFocus(userId, session.getTaskId(), delta, now);
    }

    private boolean resolveTaskCompleted(FocusSession session) {
        if (session.getTaskId() == null) {
            return false;
        }
        return taskService.findFocusTask(session.getUserId(), session.getTaskId())
                .map(FocusTaskInfo::completed)
                .orElse(false);
    }

    private void persistAndDeletePointer(FocusSession session) {
        updateSession(session);
        deletePointer(session);
    }

    private void updateSession(FocusSession session) {
        focusSessionMapper.update(null, Wrappers.<FocusSession>lambdaUpdate()
                .eq(FocusSession::getId, session.getId())
                .eq(FocusSession::getUserId, session.getUserId())
                .set(FocusSession::getStatus, session.getStatus())
                .set(FocusSession::getAccumulatedSeconds, session.getAccumulatedSeconds())
                .set(FocusSession::getLastResumeAt, session.getLastResumeAt())
                .set(FocusSession::getLastHeartbeatAt, session.getLastHeartbeatAt())
                .set(FocusSession::getPauseStartedAt, session.getPauseStartedAt())
                .set(FocusSession::getEndedAt, session.getEndedAt())
                .set(FocusSession::getEndReason, session.getEndReason()));
    }

    private void deletePointer(FocusSession session) {
        deletePointer(session.getUserId(), session.getId());
    }

    private void deletePointer(String userId, String sessionId) {
        userActiveFocusMapper.deleteByUserAndSession(userId, sessionId);
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
    }

    private void requireUser(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, UNAUTHORIZED_MESSAGE);
        }
        userService.getCurrentUser(userId);
    }

    private record StartValues(String taskId, int plannedSeconds) {
    }
}
