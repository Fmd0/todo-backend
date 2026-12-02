package org.example.todobackend.module.task.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.task.constant.TaskConstants;
import org.example.todobackend.module.task.convert.TaskConverter;
import org.example.todobackend.module.task.dto.FocusTaskInfo;
import org.example.todobackend.module.task.dto.FocusTaskSummary;
import org.example.todobackend.module.task.dto.TaskResponse;
import org.example.todobackend.module.task.dto.TaskSaveRequest;
import org.example.todobackend.module.task.entity.Task;
import org.example.todobackend.module.task.mapper.TaskMapper;
import org.example.todobackend.module.task.service.ActiveFocusChecker;
import org.example.todobackend.module.task.service.TaskService;
import org.example.todobackend.module.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class TaskServiceImpl implements TaskService {

    private static final String TASK_NOT_FOUND_MESSAGE = "任务不存在";

    private static final String UNAUTHORIZED_MESSAGE = "登录已失效，请重新登录";

    private static final long MIN_UPDATED_AT_ADVANCE_MILLIS = 1L;

    private final TaskMapper taskMapper;

    private final TaskConverter taskConverter;

    private final UserService userService;

    private final ActiveFocusChecker activeFocusChecker;

    private final Clock clock;

    public TaskServiceImpl(TaskMapper taskMapper, TaskConverter taskConverter, UserService userService,
                           ActiveFocusChecker activeFocusChecker, Clock clock) {
        this.taskMapper = taskMapper;
        this.taskConverter = taskConverter;
        this.userService = userService;
        this.activeFocusChecker = activeFocusChecker;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskResponse> listByDate(String userId, String date) {
        requireUser(userId);
        LocalDate taskDate = LocalDate.parse(date);
        List<Task> tasks = taskMapper.selectList(Wrappers.<Task>lambdaQuery().eq(Task::getUserId, userId).eq(
            Task::getTaskDate, taskDate).orderByAsc(Task::getCreatedAt).orderByAsc(Task::getId));
        return tasks.stream().map(taskConverter::toResponse).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskResponse create(String userId, TaskSaveRequest request) {
        requireUser(userId);
        TaskValues values = toValues(request);
        LocalDateTime now = now();

        Task task = new Task();
        task.setId(UUID.randomUUID().toString());
        task.setUserId(userId);
        task.setTitle(values.getTitle());
        task.setDurationMinutes(values.getDurationMinutes());
        task.setTimeType(values.getTimeType());
        task.setTaskDate(values.getDate());
        task.setEmoji(values.getEmoji());
        task.setIconTone(values.getIconTone());
        task.setNotes(values.getNotes());
        task.setCompleted(false);
        task.setFocusedSeconds(0L);
        task.setCreatedAt(now);
        task.setUpdatedAt(now);

        int insertedRows = taskMapper.insert(task);
        if (insertedRows != 1) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.message());
        }

        log.info("task created, userId={}, taskId={}", userId, task.getId());
        return taskConverter.toResponse(task);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskResponse update(String userId, String taskId, TaskSaveRequest request) {
        requireUser(userId);
        Task task = findOwnedTask(userId, taskId);
        if (task == null) {
            throw taskNotFound();
        }

        TaskValues values = toValues(request);
        LocalDateTime updatedAt = nextUpdatedAt(task.getUpdatedAt());
        LambdaUpdateWrapper<Task> updateWrapper = Wrappers.<Task>lambdaUpdate()
            .eq(Task::getId, taskId)
            .eq(Task::getUserId, userId)
            .set(Task::getTitle, values.getTitle())
            .set(Task::getDurationMinutes, values.getDurationMinutes())
            .set(Task::getTimeType, values.getTimeType())
            .set(Task::getTaskDate, values.getDate())
            .set(Task::getEmoji, values.getEmoji())
            .set(Task::getIconTone, values.getIconTone())
            .set(Task::getNotes, values.getNotes())
            .set(Task::getUpdatedAt, updatedAt);

        int updatedRows = taskMapper.update(null, updateWrapper);
        if (updatedRows == 0) {
            throw taskNotFound();
        }

        task.setTitle(values.getTitle());
        task.setDurationMinutes(values.getDurationMinutes());
        task.setTimeType(values.getTimeType());
        task.setTaskDate(values.getDate());
        task.setEmoji(values.getEmoji());
        task.setIconTone(values.getIconTone());
        task.setNotes(values.getNotes());
        task.setUpdatedAt(updatedAt);

        log.info("task updated, userId={}, taskId={}", userId, taskId);
        return taskConverter.toResponse(task);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String userId, String taskId) {
        userService.lockUser(userId);
        if (activeFocusChecker.isTaskInActiveFocus(userId, taskId)) {
            throw new BusinessException(ErrorCode.TASK_IN_ACTIVE_FOCUS, ErrorCode.TASK_IN_ACTIVE_FOCUS.message());
        }
        int deletedRows = taskMapper.delete(
            Wrappers.<Task>lambdaQuery().eq(Task::getId, taskId).eq(Task::getUserId, userId));
        if (deletedRows == 0) {
            throw taskNotFound();
        }
        log.info("task deleted, userId={}, taskId={}", userId, taskId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public Optional<FocusTaskInfo> settleFocus(String userId, String taskId, long deltaSeconds, LocalDateTime now) {
        // 必须在已锁定会话的事务中调用；delta=0 时只锁定并读取任务快照。
        if (deltaSeconds < 0) {
            throw new IllegalArgumentException("deltaSeconds must not be negative");
        }
        Task task = taskMapper.selectForFocusUpdate(taskId, userId);
        if (task == null) {
            return Optional.empty();
        }
        if (deltaSeconds == 0) {
            return Optional.of(toFocusTaskInfo(task));
        }

        long newFocusedSeconds = task.getFocusedSeconds() + deltaSeconds;
        long requiredSeconds = (long) task.getDurationMinutes() * 60L;
        boolean completed = task.isCompleted() || newFocusedSeconds >= requiredSeconds;
        taskMapper.update(null, Wrappers.<Task>lambdaUpdate()
            .eq(Task::getId, task.getId())
            .eq(Task::getUserId, userId)
            .set(Task::getFocusedSeconds, newFocusedSeconds)
            .set(Task::isCompleted, completed)
            .set(Task::getUpdatedAt, now));
        return Optional.of(new FocusTaskInfo(task.getId(), task.getDurationMinutes(), newFocusedSeconds, completed));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FocusTaskInfo> findFocusTask(String userId, String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return Optional.empty();
        }
        Task task = taskMapper.selectOne(
            Wrappers.<Task>lambdaQuery().eq(Task::getId, taskId).eq(Task::getUserId, userId));
        return Optional.ofNullable(task).map(this::toFocusTaskInfo);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FocusTaskSummary> findFocusTaskSummary(String userId, String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return Optional.empty();
        }
        Task task = taskMapper.selectOne(
            Wrappers.<Task>lambdaQuery().eq(Task::getId, taskId).eq(Task::getUserId, userId));
        return Optional.ofNullable(task).map(
            value -> new FocusTaskSummary(value.getId(), value.getTitle(), value.getEmoji(), value.getIconTone(),
                                          value.getDurationMinutes(), value.getFocusedSeconds(), value.isCompleted()));
    }

    private FocusTaskInfo toFocusTaskInfo(Task task) {
        return new FocusTaskInfo(task.getId(), task.getDurationMinutes(), task.getFocusedSeconds(), task.isCompleted());
    }

    private void requireUser(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, UNAUTHORIZED_MESSAGE);
        }
        userService.getCurrentUser(userId);
    }

    private Task findOwnedTask(String userId, String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return null;
        }
        return taskMapper.selectOne(Wrappers.<Task>lambdaQuery().eq(Task::getId, taskId).eq(Task::getUserId, userId));
    }

    private TaskValues toValues(TaskSaveRequest request) {
        if (request == null) {
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("title", "任务标题不能为空");
            fields.put("durationMinutes", "请输入专注时长");
            fields.put("timeType", "请选择任务时间段");
            fields.put("date", "请选择任务日期");
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "任务标题不能为空", fields);
        }
        String title = request.getTitle() == null ? null : request.getTitle().strip();
        String emoji = request.getEmoji() == null || request.getEmoji().isEmpty() ? null : request.getEmoji();
        String iconTone =
            request.getIconTone() == null || request.getIconTone().isEmpty() ? TaskConstants.DEFAULT_ICON_TONE
                : request.getIconTone();
        String notes = request.getNotes() == null || request.getNotes().isBlank() ? null : request.getNotes().strip();
        return new TaskValues(title, request.getDurationMinutes(), request.getTimeType(),
                              LocalDate.parse(request.getDate()), emoji, iconTone, notes);
    }

    private BusinessException taskNotFound() {
        return new BusinessException(ErrorCode.TASK_NOT_FOUND, TASK_NOT_FOUND_MESSAGE);
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
    }

    private LocalDateTime nextUpdatedAt(LocalDateTime current) {
        LocalDateTime candidate = now();
        if (!candidate.isAfter(current)) {
            return current.plusNanos(MIN_UPDATED_AT_ADVANCE_MILLIS * 1_000_000L);
        }
        return candidate;
    }

    @Getter
    @AllArgsConstructor
    private static class TaskValues {

        private final String title;

        private final int durationMinutes;

        private final String timeType;

        private final LocalDate date;

        private final String emoji;

        private final String iconTone;

        private final String notes;
    }
}
