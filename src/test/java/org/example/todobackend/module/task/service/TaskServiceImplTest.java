package org.example.todobackend.module.task.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.task.convert.TaskConverter;
import org.example.todobackend.module.task.dto.FocusTaskInfo;
import org.example.todobackend.module.task.dto.FocusTaskSummary;
import org.example.todobackend.module.task.dto.TaskResponse;
import org.example.todobackend.module.task.dto.TaskSaveRequest;
import org.example.todobackend.module.task.entity.Task;
import org.example.todobackend.module.task.mapper.TaskMapper;
import org.example.todobackend.module.task.service.ActiveFocusChecker;
import org.example.todobackend.module.task.service.impl.TaskServiceImpl;
import org.example.todobackend.module.user.service.UserService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceImplTest {

    private static final String USER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final String TASK_ID = "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10";
    private static final Instant NOW = Instant.parse("2026-11-26T01:00:00Z");

    @Mock
    private TaskMapper taskMapper;
    @Mock
    private UserService userService;
    @Mock
    private ActiveFocusChecker activeFocusChecker;

    private TaskServiceImpl taskService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Task.class);
    }

    @BeforeEach
    void setUp() {
        TaskConverter converter = Mappers.getMapper(TaskConverter.class);
        taskService = new TaskServiceImpl(taskMapper, converter, userService, activeFocusChecker,
                                                       Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void listByDateReturnsOnlyMapperRowsAndPreservesOrder() {
        when(taskMapper.selectList(any())).thenReturn(List.of(existingTask(TASK_ID, NOW), existingTask(
                "6f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f11", NOW.plusSeconds(1))));

        List<TaskResponse> response = taskService.listByDate(USER_ID, "2026-11-25");

        assertThat(response).hasSize(2);
        assertThat(response.get(0).getId()).isEqualTo(TASK_ID);
        assertThat(response.get(1).getId()).isEqualTo("6f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f11");
        assertThat(response.get(0).getDate()).isEqualTo("2026-11-25");
        verify(userService).getCurrentUser(USER_ID);
    }

    @Test
    void listByDateReturnsEmptyList() {
        when(taskMapper.selectList(any())).thenReturn(List.of());

        assertThat(taskService.listByDate(USER_ID, "2026-11-25")).isEmpty();
    }

    @Test
    void listByDateRejectsMissingUser() {
        when(userService.getCurrentUser(USER_ID))
                .thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录"));

        assertThatThrownBy(() -> taskService.listByDate(USER_ID, "2026-11-25"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    @Test
    void createWritesDefaultsAndServerControlledFields() {
        when(taskMapper.insert(any(Task.class))).thenReturn(1);

        TaskResponse response = taskService.create(USER_ID, new TaskSaveRequest(
                " 写周报 ", 30, "afternoon", "2026-11-25", "📝", "afternoon", " 先整理数据 "));

        ArgumentCaptor<Task> taskCaptor = ArgumentCaptor.forClass(Task.class);
        verify(taskMapper).insert(taskCaptor.capture());
        Task task = taskCaptor.getValue();

        assertThat(UUID.fromString(task.getId()).version()).isEqualTo(4);
        assertThat(task.getUserId()).isEqualTo(USER_ID);
        assertThat(task.getTitle()).isEqualTo("写周报");
        assertThat(task.getDurationMinutes()).isEqualTo(30);
        assertThat(task.getTimeType()).isEqualTo("afternoon");
        assertThat(task.getTaskDate()).isEqualTo(LocalDate.of(2026, 11, 25));
        assertThat(task.getEmoji()).isEqualTo("📝");
        assertThat(task.getIconTone()).isEqualTo("afternoon");
        assertThat(task.getNotes()).isEqualTo("先整理数据");
        assertThat(task.isCompleted()).isFalse();
        assertThat(task.getFocusedSeconds()).isZero();
        assertThat(task.getCreatedAt()).isEqualTo(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
        assertThat(task.getUpdatedAt()).isEqualTo(task.getCreatedAt());

        assertThat(response.getId()).isEqualTo(task.getId());
        assertThat(response.getTitle()).isEqualTo("写周报");
        assertThat(response.isCompleted()).isFalse();
        assertThat(response.getFocusedSeconds()).isZero();
        assertThat(response.getIconTone()).isEqualTo("afternoon");
    }

    @Test
    void createAppliesOptionalDefaults() {
        when(taskMapper.insert(any(Task.class))).thenReturn(1);

        TaskResponse response = taskService.create(USER_ID, new TaskSaveRequest(
                "最小任务", 1, "anytime", "2026-11-25", null, null, null));

        assertThat(response.getEmoji()).isNull();
        assertThat(response.getNotes()).isNull();
        assertThat(response.getIconTone()).isEqualTo("neutral");
    }

    @Test
    void createRejectsMissingRequiredFieldsWithoutInsert() {
        assertThatThrownBy(() -> taskService.create(USER_ID, null))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(exception.getMessage()).isEqualTo("任务标题不能为空");
                    assertThat(exception.getFields())
                            .containsEntry("title", "任务标题不能为空")
                            .containsEntry("durationMinutes", "请输入专注时长")
                            .containsEntry("timeType", "请选择任务时间段")
                            .containsEntry("date", "请选择任务日期");
                });

        verify(taskMapper, never()).insert(any(Task.class));
    }

    @Test
    void createRejectsMissingUser() {
        when(userService.getCurrentUser(USER_ID))
                .thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录"));

        assertThatThrownBy(() -> taskService.create(USER_ID, validRequest()))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

        verify(taskMapper, never()).insert(any(Task.class));
    }

    @Test
    void updateReplacesSnapshotAndPreservesFocusFields() {
        Task existing = existingTask(TASK_ID, NOW);
        existing.setCompleted(true);
        existing.setFocusedSeconds(600);
        when(taskMapper.selectOne(any())).thenReturn(existing);
        when(taskMapper.update(isNull(), any())).thenReturn(1);

        TaskResponse response = taskService.update(USER_ID, TASK_ID, new TaskSaveRequest(
                "更新后的标题", 45, "evening", "2026-11-26", "📝", "evening", "新备注"));

        assertThat(response.getTitle()).isEqualTo("更新后的标题");
        assertThat(response.getDurationMinutes()).isEqualTo(45);
        assertThat(response.getTimeType()).isEqualTo("evening");
        assertThat(response.getDate()).isEqualTo("2026-11-26");
        assertThat(response.getEmoji()).isEqualTo("📝");
        assertThat(response.getIconTone()).isEqualTo("evening");
        assertThat(response.getNotes()).isEqualTo("新备注");
        assertThat(response.isCompleted()).isTrue();
        assertThat(response.getFocusedSeconds()).isEqualTo(600);
        assertThat(response.getCreatedAt()).isEqualTo(NOW);
        assertThat(response.getUpdatedAt()).isEqualTo(NOW.plusMillis(1));
        verify(taskMapper).update(isNull(), any());
    }

    @Test
    void updateClearsOptionalFieldsAndResetsIconToneToNeutral() {
        Task existing = existingTask(TASK_ID, NOW);
        when(taskMapper.selectOne(any())).thenReturn(existing);
        when(taskMapper.update(isNull(), any())).thenReturn(1);

        TaskResponse response = taskService.update(USER_ID, TASK_ID, new TaskSaveRequest(
                "写周报", 30, "afternoon", "2026-11-25", null, null, null));

        assertThat(response.getEmoji()).isNull();
        assertThat(response.getNotes()).isNull();
        assertThat(response.getIconTone()).isEqualTo("neutral");
        assertThat(response.getFocusedSeconds()).isEqualTo(600);
        assertThat(response.isCompleted()).isTrue();
    }

    @Test
    void updateRejectsMissingTaskWithoutWrite() {
        when(taskMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> taskService.update(USER_ID, TASK_ID, validRequest()))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.TASK_NOT_FOUND);
                    assertThat(exception.getMessage()).isEqualTo("任务不存在");
                });

        verify(taskMapper, never()).update(any(), any());
    }

    @Test
    void updateRejectsMissingUser() {
        when(userService.getCurrentUser(USER_ID))
                .thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录"));

        assertThatThrownBy(() -> taskService.update(USER_ID, TASK_ID, validRequest()))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

        verify(taskMapper, never()).update(any(), any());
    }

    @Test
    void updateReturnsNotFoundWhenConcurrentDeleteWins() {
        when(taskMapper.selectOne(any())).thenReturn(existingTask(TASK_ID, NOW));
        when(taskMapper.update(isNull(), any())).thenReturn(0);

        assertThatThrownBy(() -> taskService.update(USER_ID, TASK_ID, validRequest()))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.TASK_NOT_FOUND));
    }

    @Test
    void deleteRemovesOwnedTask() {
        when(taskMapper.delete(any())).thenReturn(1);

        taskService.delete(USER_ID, TASK_ID);

        verify(userService).lockUser(USER_ID);
        verify(activeFocusChecker).isTaskInActiveFocus(USER_ID, TASK_ID);
        verify(taskMapper).delete(any());
    }

    @Test
    void deleteReturnsNotFoundForMissingOrForeignTask() {
        when(taskMapper.delete(any())).thenReturn(0);

        assertThatThrownBy(() -> taskService.delete(USER_ID, TASK_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.TASK_NOT_FOUND));
    }

    @Test
    void deleteRejectsMissingUser() {
        org.mockito.Mockito.doThrow(new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录"))
                .when(userService).lockUser(USER_ID);

        assertThatThrownBy(() -> taskService.delete(USER_ID, TASK_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

        verify(taskMapper, never()).delete(any());
    }

    @Test
    void deleteRejectsTaskInActiveFocus() {
        when(activeFocusChecker.isTaskInActiveFocus(USER_ID, TASK_ID)).thenReturn(true);

        assertThatThrownBy(() -> taskService.delete(USER_ID, TASK_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.TASK_IN_ACTIVE_FOCUS);
                    assertThat(exception.getMessage()).isEqualTo("任务正在专注中，无法删除");
                });

        verify(taskMapper, never()).delete(any());
    }

    private TaskSaveRequest validRequest() {
        return new TaskSaveRequest("写周报", 30, "afternoon", "2026-11-25", "📝", "afternoon", "先整理数据");
    }

    @Test
    void settleFocusAddsSecondsAndCompletesTaskAtCurrentDuration() {
        Task task = existingTask(TASK_ID, NOW);
        task.setCompleted(false);
        task.setFocusedSeconds(0);
        when(taskMapper.selectForFocusUpdate(TASK_ID, USER_ID)).thenReturn(task);
        when(taskMapper.update(isNull(), any())).thenReturn(1);

        Optional<FocusTaskInfo> result = taskService.settleFocus(
                USER_ID, TASK_ID, 1800, LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));

        assertThat(result).isPresent();
        assertThat(result.get().getFocusedSeconds()).isEqualTo(1800);
        assertThat(result.get().isCompleted()).isTrue();
        assertThat(result.get().getDurationMinutes()).isEqualTo(30);
        verify(taskMapper).update(isNull(), any());
    }

    @Test
    void settleFocusZeroDeltaOnlyChecksAndLocksTask() {
        Task task = existingTask(TASK_ID, NOW);
        when(taskMapper.selectForFocusUpdate(TASK_ID, USER_ID)).thenReturn(task);

        Optional<FocusTaskInfo> result = taskService.settleFocus(
                USER_ID, TASK_ID, 0, LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));

        assertThat(result).contains(new FocusTaskInfo(TASK_ID, 30, 600, true));
        verify(taskMapper, never()).update(any(), any());
    }

    @Test
    void settleFocusReturnsEmptyWhenTaskMissing() {
        when(taskMapper.selectForFocusUpdate(TASK_ID, USER_ID)).thenReturn(null);

        assertThat(taskService.settleFocus(USER_ID, TASK_ID, 10,
                LocalDateTime.ofInstant(NOW, ZoneOffset.UTC))).isEmpty();
        verify(taskMapper, never()).update(any(), any());
    }

    @Test
    void settleFocusRejectsNegativeDeltaWithoutQuery() {
        assertThatThrownBy(() -> taskService.settleFocus(USER_ID, TASK_ID, -1,
                LocalDateTime.ofInstant(NOW, ZoneOffset.UTC)))
                .isInstanceOf(IllegalArgumentException.class);

        verify(taskMapper, never()).selectForFocusUpdate(any(), any());
    }

    @Test
    void findFocusTaskReturnsCurrentSnapshotOrEmpty() {
        Task task = existingTask(TASK_ID, NOW);
        when(taskMapper.selectOne(any())).thenReturn(task);

        assertThat(taskService.findFocusTask(USER_ID, TASK_ID))
                .contains(new FocusTaskInfo(TASK_ID, 30, 600, true));

        when(taskMapper.selectOne(any())).thenReturn(null);
        assertThat(taskService.findFocusTask(USER_ID, TASK_ID)).isEmpty();
        assertThat(taskService.findFocusTask(USER_ID, " ")).isEmpty();
    }

    @Test
    void findFocusTaskSummaryReturnsReadOnlyFields() {
        Task task = existingTask(TASK_ID, NOW);
        when(taskMapper.selectOne(any())).thenReturn(task);

        Optional<FocusTaskSummary> result = taskService.findFocusTaskSummary(USER_ID, TASK_ID);

        assertThat(result).contains(new FocusTaskSummary(TASK_ID, "写周报", "📝", "afternoon",
                30, 600, true));
        assertThat(taskService.findFocusTaskSummary(USER_ID, " ")).isEmpty();
    }

    private Task existingTask(String id, Instant createdAt) {
        Task task = new Task();
        task.setId(id);
        task.setUserId(USER_ID);
        task.setTitle("写周报");
        task.setDurationMinutes(30);
        task.setTimeType("afternoon");
        task.setTaskDate(LocalDate.of(2026, 11, 25));
        task.setEmoji("📝");
        task.setIconTone("afternoon");
        task.setNotes("先整理数据");
        task.setCompleted(true);
        task.setFocusedSeconds(600);
        LocalDateTime timestamp = LocalDateTime.ofInstant(createdAt, ZoneOffset.UTC);
        task.setCreatedAt(timestamp);
        task.setUpdatedAt(timestamp);
        return task;
    }
}
