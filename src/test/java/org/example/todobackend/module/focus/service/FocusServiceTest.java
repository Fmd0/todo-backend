package org.example.todobackend.module.focus.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.focus.dto.ActiveFocusResponse;
import org.example.todobackend.module.focus.dto.FocusSessionResponse;
import org.example.todobackend.module.focus.dto.FocusStartRequest;
import org.example.todobackend.module.focus.entity.FocusOutbox;
import org.example.todobackend.module.focus.entity.FocusSession;
import org.example.todobackend.module.focus.entity.UserActiveFocus;
import org.example.todobackend.module.focus.mapper.FocusOutboxMapper;
import org.example.todobackend.module.focus.mapper.FocusSessionMapper;
import org.example.todobackend.module.focus.mapper.UserActiveFocusMapper;
import org.example.todobackend.module.focus.outbox.FocusOutboxRecorder;
import org.example.todobackend.module.focus.service.impl.FocusServiceImpl;
import org.example.todobackend.module.task.dto.FocusTaskInfo;
import org.example.todobackend.module.task.dto.FocusTaskSummary;
import org.example.todobackend.module.task.service.TaskService;
import org.example.todobackend.module.user.service.UserService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FocusServiceTest {

    private static final String USER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final String OTHER_USER_ID = "8c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final String SESSION_ID = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";
    private static final String OLD_SESSION_ID = "b1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";
    private static final String TASK_ID = "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10";
    private static final Instant NOW = Instant.parse("2026-11-27T05:00:00Z");
    private static final LocalDateTime NOW_LOCAL = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);

    @Mock
    private FocusSessionMapper focusSessionMapper;
    @Mock
    private UserActiveFocusMapper userActiveFocusMapper;
    @Mock
    private FocusOutboxMapper focusOutboxMapper;
    @Mock
    private TaskService taskService;
    @Mock
    private UserService userService;

    private FocusServiceImpl focusService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, FocusSession.class);
        TableInfoHelper.initTableInfo(assistant, UserActiveFocus.class);
    }

    @BeforeEach
    void setUp() {
        lenient().when(focusOutboxMapper.insert(any(FocusOutbox.class))).thenReturn(1);
        focusService = new FocusServiceImpl(
                focusSessionMapper, userActiveFocusMapper, taskService, userService,
                new FocusOutboxRecorder(focusOutboxMapper),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void startFreeSessionCreatesRunningSessionAndPointer() {
        when(focusSessionMapper.insert(any(FocusSession.class))).thenReturn(1);
        when(userActiveFocusMapper.insert(any(UserActiveFocus.class))).thenReturn(1);

        FocusSessionResponse response = focusService.start(USER_ID, new FocusStartRequest(null, 600));

        assertThat(response.getStatus()).isEqualTo("running");
        assertThat(response.getTaskId()).isNull();
        assertThat(response.getPlannedSeconds()).isEqualTo(600);
        assertThat(response.getAccumulatedSeconds()).isZero();
        assertThat(response.isTaskCompleted()).isFalse();
        assertThat(response.getStartedAt()).isEqualTo(NOW);
        assertThat(response.getEndedAt()).isNull();
        assertThat(response.getEndReason()).isNull();
        assertThat(response.getServerTime()).isEqualTo(NOW);

        ArgumentCaptor<FocusSession> sessionCaptor = ArgumentCaptor.forClass(FocusSession.class);
        verify(focusSessionMapper).insert(sessionCaptor.capture());
        FocusSession session = sessionCaptor.getValue();
        assertThat(UUID.fromString(session.getId()).version()).isEqualTo(4);
        assertThat(session.getUserId()).isEqualTo(USER_ID);
        assertThat(session.getStatus()).isEqualTo("running");
        assertThat(session.getStartedAt()).isEqualTo(NOW_LOCAL);
        assertThat(session.getLastResumeAt()).isEqualTo(NOW_LOCAL);
        assertThat(session.getLastHeartbeatAt()).isEqualTo(NOW_LOCAL);
        assertThat(session.getPauseStartedAt()).isNull();

        ArgumentCaptor<UserActiveFocus> pointerCaptor = ArgumentCaptor.forClass(UserActiveFocus.class);
        verify(userActiveFocusMapper).insert(pointerCaptor.capture());
        assertThat(pointerCaptor.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(pointerCaptor.getValue().getSessionId()).isEqualTo(session.getId());
        verify(userService).lockUser(USER_ID);
    }

    @Test
    void startTaskSessionValidatesRemainingTime() {
        when(taskService.findFocusTask(USER_ID, TASK_ID))
                .thenReturn(Optional.of(new FocusTaskInfo(TASK_ID, 30, 0, false)));
        when(focusSessionMapper.insert(any(FocusSession.class))).thenReturn(1);
        when(userActiveFocusMapper.insert(any(UserActiveFocus.class))).thenReturn(1);

        FocusSessionResponse response = focusService.start(
                USER_ID, new FocusStartRequest(TASK_ID, 1800));

        assertThat(response.getStatus()).isEqualTo("running");
        assertThat(response.getTaskId()).isEqualTo(TASK_ID);
        assertThat(response.isTaskCompleted()).isFalse();
        verify(taskService).findFocusTask(USER_ID, TASK_ID);
    }

    @Test
    void startRejectsInvalidFreeDurationsAndTaskIds() {
        assertThatThrownBy(() -> focusService.start(USER_ID, new FocusStartRequest(null, 59)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getFields()).containsEntry("plannedSeconds",
                                "自由专注时长必须在 60 到 3600 秒之间"));
        assertThatThrownBy(() -> focusService.start(USER_ID, new FocusStartRequest(null, 3601)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
        assertThatThrownBy(() -> focusService.start(USER_ID, new FocusStartRequest("not-uuid", 600)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getFields()).containsEntry("taskId", "任务 ID 不合法"));
        assertThatThrownBy(() -> focusService.start(USER_ID, new FocusStartRequest(null, 0)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getFields()).containsEntry("plannedSeconds", "计划时长必须大于 0"));
        assertThatThrownBy(() -> focusService.start(USER_ID, new FocusStartRequest(null, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getFields()).containsEntry("plannedSeconds", "请输入计划时长"));

        verify(focusSessionMapper, never()).insert(any(FocusSession.class));
    }

    @Test
    void startRejectsCompletedOrFullyFocusedTask() {
        when(taskService.findFocusTask(USER_ID, TASK_ID))
                .thenReturn(Optional.of(new FocusTaskInfo(TASK_ID, 30, 1800, true)));

        assertThatThrownBy(() -> focusService.start(USER_ID, new FocusStartRequest(TASK_ID, 60)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.TASK_ALREADY_COMPLETED));

        when(taskService.findFocusTask(USER_ID, TASK_ID))
                .thenReturn(Optional.of(new FocusTaskInfo(TASK_ID, 30, 1800, false)));

        assertThatThrownBy(() -> focusService.start(USER_ID, new FocusStartRequest(TASK_ID, 60)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.TASK_ALREADY_COMPLETED));
    }

    @Test
    void startRejectsPlannedSecondsBeyondTaskRemaining() {
        when(taskService.findFocusTask(USER_ID, TASK_ID))
                .thenReturn(Optional.of(new FocusTaskInfo(TASK_ID, 30, 600, false)));

        assertThatThrownBy(() -> focusService.start(USER_ID, new FocusStartRequest(TASK_ID, 1201)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getFields()).containsEntry("plannedSeconds",
                                "计划时长不能超过任务剩余时长"));
    }

    @Test
    void startTerminatesOldRunningFreeSessionThenCreatesNewOne() {
        FocusSession old = session(OLD_SESSION_ID, "running", null, 1800, 0, NOW_LOCAL.minusSeconds(600), null, null, null);
        UserActiveFocus pointer = pointer(OLD_SESSION_ID);
        when(userActiveFocusMapper.selectById(USER_ID)).thenReturn(pointer);
        when(focusSessionMapper.selectByIdForUpdate(OLD_SESSION_ID)).thenReturn(old);
        when(focusSessionMapper.insert(any(FocusSession.class))).thenReturn(1);
        when(userActiveFocusMapper.insert(any(UserActiveFocus.class))).thenReturn(1);

        FocusSessionResponse response = focusService.start(USER_ID, new FocusStartRequest(null, 600));

        assertThat(old.getStatus()).isEqualTo("terminated");
        assertThat(old.getEndReason()).isEqualTo("new_session");
        assertThat(old.getAccumulatedSeconds()).isEqualTo(600);
        assertThat(old.getEndedAt()).isEqualTo(NOW_LOCAL);
        assertThat(response.getStatus()).isEqualTo("running");
        verify(userActiveFocusMapper).deleteByUserAndSession(USER_ID, OLD_SESSION_ID);
    }

    @Test
    void startCompletesOldRunningSessionWhenPlannedReached() {
        FocusSession old = session(OLD_SESSION_ID, "running", null, 600, 0, NOW_LOCAL.minusSeconds(600), null, null, null);
        when(userActiveFocusMapper.selectById(USER_ID)).thenReturn(pointer(OLD_SESSION_ID));
        when(focusSessionMapper.selectByIdForUpdate(OLD_SESSION_ID)).thenReturn(old);
        when(focusSessionMapper.insert(any(FocusSession.class))).thenReturn(1);
        when(userActiveFocusMapper.insert(any(UserActiveFocus.class))).thenReturn(1);

        focusService.start(USER_ID, new FocusStartRequest(null, 60));

        assertThat(old.getStatus()).isEqualTo("completed");
        assertThat(old.getEndReason()).isEqualTo("normal");
        assertThat(old.getAccumulatedSeconds()).isEqualTo(600);
    }

    @Test
    void startTerminatesOldPausedSessionWithoutSettling() {
        FocusSession old = session(OLD_SESSION_ID, "paused", null, 1800, 300,
                NOW_LOCAL.minusSeconds(600), NOW_LOCAL.minusSeconds(60), null, null);
        when(userActiveFocusMapper.selectById(USER_ID)).thenReturn(pointer(OLD_SESSION_ID));
        when(focusSessionMapper.selectByIdForUpdate(OLD_SESSION_ID)).thenReturn(old);
        when(focusSessionMapper.insert(any(FocusSession.class))).thenReturn(1);
        when(userActiveFocusMapper.insert(any(UserActiveFocus.class))).thenReturn(1);

        focusService.start(USER_ID, new FocusStartRequest(null, 60));

        assertThat(old.getStatus()).isEqualTo("terminated");
        assertThat(old.getEndReason()).isEqualTo("new_session");
        assertThat(old.getAccumulatedSeconds()).isEqualTo(300);
        assertThat(old.getEndedAt()).isEqualTo(NOW_LOCAL);
    }

    @Test
    void startTerminatesOldTaskSessionAsTaskDeletedWhenTaskMissing() {
        FocusSession old = session(OLD_SESSION_ID, "running", TASK_ID, 1800, 0,
                NOW_LOCAL.minusSeconds(600), null, null, null);
        when(userActiveFocusMapper.selectById(USER_ID)).thenReturn(pointer(OLD_SESSION_ID));
        when(focusSessionMapper.selectByIdForUpdate(OLD_SESSION_ID)).thenReturn(old);
        when(taskService.settleFocus(eq(USER_ID), eq(TASK_ID), anyLong(), any()))
                .thenReturn(Optional.empty());
        when(focusSessionMapper.insert(any(FocusSession.class))).thenReturn(1);
        when(userActiveFocusMapper.insert(any(UserActiveFocus.class))).thenReturn(1);

        focusService.start(USER_ID, new FocusStartRequest(null, 60));

        assertThat(old.getStatus()).isEqualTo("terminated");
        assertThat(old.getEndReason()).isEqualTo("task_deleted");
        assertThat(old.getAccumulatedSeconds()).isEqualTo(600);
    }

    @Test
    void startPointerConflictReturns409() {
        when(focusSessionMapper.insert(any(FocusSession.class))).thenReturn(1);
        when(userActiveFocusMapper.insert(any(UserActiveFocus.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));

        assertThatThrownBy(() -> focusService.start(USER_ID, new FocusStartRequest(null, 600)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FOCUS_SESSION_CONFLICT));
    }

    @Test
    void heartbeatSettlesRunningSession() {
        FocusSession session = session(SESSION_ID, "running", null, 1800, 0,
                NOW_LOCAL.minusSeconds(600), null, null, null);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        FocusSessionResponse response = focusService.heartbeat(USER_ID, SESSION_ID);

        assertThat(response.getStatus()).isEqualTo("running");
        assertThat(response.getAccumulatedSeconds()).isEqualTo(600);
        assertThat(response.getServerTime()).isEqualTo(NOW);
        assertThat(session.getLastResumeAt()).isEqualTo(NOW_LOCAL.minusSeconds(600).plusSeconds(600));
        verify(focusSessionMapper).update(isNull(), any());
    }

    @Test
    void heartbeatWritesOutboxWithActualDelta() {
        FocusSession session = session(SESSION_ID, "running", null, 1800, 0,
                NOW_LOCAL.minusSeconds(600), null, null, null);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        focusService.heartbeat(USER_ID, SESSION_ID);

        ArgumentCaptor<FocusOutbox> captor = ArgumentCaptor.forClass(FocusOutbox.class);
        verify(focusOutboxMapper).insert(captor.capture());
        FocusOutbox event = captor.getValue();
        assertThat(event.getCause()).isEqualTo("heartbeat");
        assertThat(event.getDeltaSeconds()).isEqualTo(600);
        assertThat(event.getAccumulatedSeconds()).isEqualTo(600);
        assertThat(event.getSettledAt()).isEqualTo(NOW_LOCAL);
        assertThat(event.getStatus()).isEqualTo("pending");
    }

    @Test
    void heartbeatCompletesSessionAtPlannedSeconds() {
        FocusSession session = session(SESSION_ID, "running", null, 600, 0,
                NOW_LOCAL.minusSeconds(600), null, null, null);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        FocusSessionResponse response = focusService.heartbeat(USER_ID, SESSION_ID);

        assertThat(response.getStatus()).isEqualTo("completed");
        assertThat(response.getEndReason()).isEqualTo("normal");
        assertThat(response.getEndedAt()).isEqualTo(NOW);
        assertThat(response.getAccumulatedSeconds()).isEqualTo(600);
        verify(userActiveFocusMapper).deleteByUserAndSession(USER_ID, SESSION_ID);
    }

    @Test
    void heartbeatOnPausedSessionDoesNotSettle() {
        FocusSession session = session(SESSION_ID, "paused", null, 1800, 300,
                NOW_LOCAL.minusSeconds(600), NOW_LOCAL.minusSeconds(60), null, null);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        FocusSessionResponse response = focusService.heartbeat(USER_ID, SESSION_ID);

        assertThat(response.getStatus()).isEqualTo("paused");
        assertThat(response.getAccumulatedSeconds()).isEqualTo(300);
        verify(focusSessionMapper, never()).update(any(), any());
    }

    @Test
    void heartbeatOnTerminalSessionIsIdempotent() {
        FocusSession session = session(SESSION_ID, "completed", null, 600, 600,
                NOW_LOCAL.minusSeconds(600), null, NOW_LOCAL.minusSeconds(10), "normal");
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        FocusSessionResponse response = focusService.heartbeat(USER_ID, SESSION_ID);

        assertThat(response.getStatus()).isEqualTo("completed");
        assertThat(response.getAccumulatedSeconds()).isEqualTo(600);
        verify(userActiveFocusMapper).deleteByUserAndSession(USER_ID, SESSION_ID);
    }

    @Test
    void heartbeatTaskMissingTerminatesTaskDeleted() {
        FocusSession session = session(SESSION_ID, "running", TASK_ID, 1800, 0,
                NOW_LOCAL.minusSeconds(600), null, null, null);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);
        when(taskService.settleFocus(eq(USER_ID), eq(TASK_ID), anyLong(), any()))
                .thenReturn(Optional.empty());

        FocusSessionResponse response = focusService.heartbeat(USER_ID, SESSION_ID);

        assertThat(response.getStatus()).isEqualTo("terminated");
        assertThat(response.getEndReason()).isEqualTo("task_deleted");
        assertThat(response.getAccumulatedSeconds()).isEqualTo(600);
        assertThat(response.isTaskCompleted()).isFalse();
    }

    @Test
    void pauseSettlesAndPausesWithoutDroppingPointer() {
        FocusSession session = session(SESSION_ID, "running", null, 1800, 0,
                NOW_LOCAL.minusSeconds(600), null, null, null);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        FocusSessionResponse response = focusService.pause(USER_ID, SESSION_ID);

        assertThat(response.getStatus()).isEqualTo("paused");
        assertThat(response.getAccumulatedSeconds()).isEqualTo(600);
        assertThat(session.getPauseStartedAt()).isEqualTo(NOW_LOCAL);
        verify(userActiveFocusMapper, never()).deleteByUserAndSession(any(), any());
    }

    @Test
    void resumeClearsPauseAndRestartsClock() {
        FocusSession session = session(SESSION_ID, "paused", null, 1800, 300,
                NOW_LOCAL.minusSeconds(600), NOW_LOCAL.minusSeconds(60), null, null);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        FocusSessionResponse response = focusService.resume(USER_ID, SESSION_ID);

        assertThat(response.getStatus()).isEqualTo("running");
        assertThat(response.getAccumulatedSeconds()).isEqualTo(300);
        assertThat(session.getLastResumeAt()).isEqualTo(NOW_LOCAL);
        assertThat(session.getPauseStartedAt()).isNull();
    }

    @Test
    void terminateRunningSettlesAndEndsWithUserTerminated() {
        FocusSession session = session(SESSION_ID, "running", null, 1800, 0,
                NOW_LOCAL.minusSeconds(600), null, null, null);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        FocusSessionResponse response = focusService.terminate(USER_ID, SESSION_ID);

        assertThat(response.getStatus()).isEqualTo("terminated");
        assertThat(response.getEndReason()).isEqualTo("user_terminated");
        assertThat(response.getAccumulatedSeconds()).isEqualTo(600);
        verify(userActiveFocusMapper).deleteByUserAndSession(USER_ID, SESSION_ID);
    }

    @Test
    void completeInsufficientDoesNotWriteOrDeletePointer() {
        FocusSession session = session(SESSION_ID, "running", null, 1800, 0,
                NOW_LOCAL.minusSeconds(10), null, null, null);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        assertThatThrownBy(() -> focusService.complete(USER_ID, SESSION_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FOCUS_NOT_COMPLETE));

        verify(focusSessionMapper, never()).update(any(), any());
        verify(userActiveFocusMapper, never()).deleteByUserAndSession(any(), any());
    }

    @Test
    void completeReachingToleranceCompletesSession() {
        FocusSession session = session(SESSION_ID, "running", null, 100, 0,
                NOW_LOCAL.minusSeconds(98), null, null, null);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        FocusSessionResponse response = focusService.complete(USER_ID, SESSION_ID);

        assertThat(response.getStatus()).isEqualTo("completed");
        assertThat(response.getEndReason()).isEqualTo("normal");
        assertThat(response.getAccumulatedSeconds()).isEqualTo(98);
        verify(userActiveFocusMapper).deleteByUserAndSession(USER_ID, SESSION_ID);
    }

    @Test
    void completePausedReturns409() {
        FocusSession session = session(SESSION_ID, "paused", null, 100, 50,
                NOW_LOCAL.minusSeconds(100), NOW_LOCAL.minusSeconds(100), null, null);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        assertThatThrownBy(() -> focusService.complete(USER_ID, SESSION_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FOCUS_NOT_RUNNING));
    }

    @Test
    void activeReturnsNullPairWhenNoPointer() {
        when(userActiveFocusMapper.selectById(USER_ID)).thenReturn(null);

        ActiveFocusResponse response = focusService.getActive(USER_ID);

        assertThat(response.getSession()).isNull();
        assertThat(response.getTask()).isNull();
        verify(focusSessionMapper, never()).selectById(any());
        verify(focusSessionMapper, never()).update(any(), any());
    }

    @Test
    void activeReturnsRunningFreeSessionWithoutTask() {
        FocusSession session = session(SESSION_ID, "running", null, 600, 100,
                NOW_LOCAL.minusSeconds(10), null, null, null);
        when(userActiveFocusMapper.selectById(USER_ID)).thenReturn(pointer(SESSION_ID));
        when(focusSessionMapper.selectById(SESSION_ID)).thenReturn(session);

        ActiveFocusResponse response = focusService.getActive(USER_ID);

        assertThat(response.getSession()).isNotNull();
        assertThat(response.getSession().getId()).isEqualTo(SESSION_ID);
        assertThat(response.getSession().getStatus()).isEqualTo("running");
        assertThat(response.getSession().getAccumulatedSeconds()).isEqualTo(100);
        assertThat(response.getSession().isTaskCompleted()).isFalse();
        assertThat(response.getSession().getServerTime()).isEqualTo(NOW);
        assertThat(response.getTask()).isNull();
        verify(focusSessionMapper, never()).update(any(), any());
        verify(userActiveFocusMapper, never()).deleteByUserAndSession(any(), any());
    }

    @Test
    void activeReturnsPausedTaskSessionWithConsistentTaskCompleted() {
        FocusSession session = session(SESSION_ID, "paused", TASK_ID, 600, 300,
                NOW_LOCAL.minusSeconds(300), NOW_LOCAL.minusSeconds(100), null, null);
        FocusTaskSummary summary = new FocusTaskSummary(TASK_ID, "写周报", "📝", "afternoon",
                30, 300, true);
        when(userActiveFocusMapper.selectById(USER_ID)).thenReturn(pointer(SESSION_ID));
        when(focusSessionMapper.selectById(SESSION_ID)).thenReturn(session);
        when(taskService.findFocusTaskSummary(USER_ID, TASK_ID)).thenReturn(Optional.of(summary));

        ActiveFocusResponse response = focusService.getActive(USER_ID);

        assertThat(response.getSession()).isNotNull();
        assertThat(response.getSession().getStatus()).isEqualTo("paused");
        assertThat(response.getSession().isTaskCompleted()).isTrue();
        assertThat(response.getTask()).isEqualTo(summary);
        verify(taskService).findFocusTaskSummary(USER_ID, TASK_ID);
        verify(focusSessionMapper, never()).update(any(), any());
        verify(userActiveFocusMapper, never()).deleteByUserAndSession(any(), any());
    }

    @Test
    void activeReturnsSessionWithNullTaskWhenTaskMissing() {
        FocusSession session = session(SESSION_ID, "running", TASK_ID, 600, 100,
                NOW_LOCAL.minusSeconds(10), null, null, null);
        when(userActiveFocusMapper.selectById(USER_ID)).thenReturn(pointer(SESSION_ID));
        when(focusSessionMapper.selectById(SESSION_ID)).thenReturn(session);
        when(taskService.findFocusTaskSummary(USER_ID, TASK_ID)).thenReturn(Optional.empty());

        ActiveFocusResponse response = focusService.getActive(USER_ID);

        assertThat(response.getSession()).isNotNull();
        assertThat(response.getSession().isTaskCompleted()).isFalse();
        assertThat(response.getTask()).isNull();
        verify(focusSessionMapper, never()).update(any(), any());
        verify(userActiveFocusMapper, never()).deleteByUserAndSession(any(), any());
    }

    @Test
    void activeIgnoresTerminalMissingOrForeignSessionWithoutRepairingPointer() {
        FocusSession session = session(SESSION_ID, "terminated", null, 600, 600,
                NOW_LOCAL.minusSeconds(600), null, NOW_LOCAL.minusSeconds(10), "user_terminated");
        when(userActiveFocusMapper.selectById(USER_ID)).thenReturn(pointer(SESSION_ID));
        when(focusSessionMapper.selectById(SESSION_ID)).thenReturn(session);

        ActiveFocusResponse response = focusService.getActive(USER_ID);

        assertThat(response.getSession()).isNull();
        assertThat(response.getTask()).isNull();
        verify(userActiveFocusMapper, never()).deleteByUserAndSession(any(), any());
        verify(focusSessionMapper, never()).update(any(), any());
    }

    @Test
    void activeIgnoresSessionOwnedByAnotherUser() {
        FocusSession session = session(SESSION_ID, "running", null, 600, 100,
                NOW_LOCAL.minusSeconds(10), null, null, null);
        session.setUserId(OTHER_USER_ID);
        when(userActiveFocusMapper.selectById(USER_ID)).thenReturn(pointer(SESSION_ID));
        when(focusSessionMapper.selectById(SESSION_ID)).thenReturn(session);

        ActiveFocusResponse response = focusService.getActive(USER_ID);

        assertThat(response.getSession()).isNull();
        assertThat(response.getTask()).isNull();
        verify(userActiveFocusMapper, never()).deleteByUserAndSession(any(), any());
        verify(focusSessionMapper, never()).update(any(), any());
    }

    @Test
    void activeMissingUserReturns401() {
        when(userService.getCurrentUser(USER_ID))
                .thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录"));

        assertThatThrownBy(() -> focusService.getActive(USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    @Test
    void sessionOfAnotherUserReturns404() {
        FocusSession session = session(SESSION_ID, "running", null, 600, 0,
                NOW_LOCAL, null, null, null);
        session.setUserId(OTHER_USER_ID);
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        assertThatThrownBy(() -> focusService.heartbeat(USER_ID, SESSION_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FOCUS_SESSION_NOT_FOUND));
    }

    @Test
    void missingUserReturns401() {
        when(userService.getCurrentUser(USER_ID))
                .thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录"));

        assertThatThrownBy(() -> focusService.heartbeat(USER_ID, SESSION_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    private FocusSession session(String id,
                                 String status,
                                 String taskId,
                                 int planned,
                                 int accumulated,
                                 LocalDateTime lastResumeAt,
                                 LocalDateTime pauseStartedAt,
                                 LocalDateTime endedAt,
                                 String endReason) {
        FocusSession session = new FocusSession();
        session.setId(id);
        session.setUserId(USER_ID);
        session.setTaskId(taskId);
        session.setStatus(status);
        session.setPlannedSeconds(planned);
        session.setAccumulatedSeconds(accumulated);
        session.setStartedAt(NOW_LOCAL.minusSeconds(1000));
        session.setLastResumeAt(lastResumeAt);
        session.setLastHeartbeatAt(lastResumeAt);
        session.setPauseStartedAt(pauseStartedAt);
        session.setEndedAt(endedAt);
        session.setEndReason(endReason);
        return session;
    }

    private UserActiveFocus pointer(String sessionId) {
        UserActiveFocus pointer = new UserActiveFocus();
        pointer.setUserId(USER_ID);
        pointer.setSessionId(sessionId);
        pointer.setUpdatedAt(NOW_LOCAL);
        return pointer;
    }
}
