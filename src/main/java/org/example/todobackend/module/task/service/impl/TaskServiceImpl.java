package org.example.todobackend.module.task.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.task.convert.TaskConverter;
import org.example.todobackend.module.task.dto.FocusTaskInfo;
import org.example.todobackend.module.task.dto.FocusTaskSummary;
import org.example.todobackend.module.task.dto.TaskResponse;
import org.example.todobackend.module.task.dto.TaskSaveRequest;
import org.example.todobackend.module.task.entity.Task;
import org.example.todobackend.module.task.mapper.TaskMapper;
import org.example.todobackend.module.task.service.TaskService;
import org.example.todobackend.module.task.validation.TaskFieldRules;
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

/**
 * 任务模块业务实现。
 *
 * <p>每个操作都先从令牌对应的用户 ID 校验用户仍存在，再按 userId 过滤任务；
 * 跨用户访问统一按任务不存在处理，避免泄露存在性。</p>
 */
@Slf4j
@Service
public class TaskServiceImpl implements TaskService {

    private static final String TASK_NOT_FOUND_MESSAGE = "任务不存在";
    private static final String UNAUTHORIZED_MESSAGE = "登录已失效，请重新登录";
    private static final long MIN_UPDATED_AT_ADVANCE_MILLIS = 1L;

    private final TaskMapper taskMapper;
    private final TaskConverter taskConverter;
    private final UserService userService;
    private final Clock clock;

    public TaskServiceImpl(TaskMapper taskMapper,
                           TaskConverter taskConverter,
                           UserService userService,
                           Clock clock) {
        this.taskMapper = taskMapper;
        this.taskConverter = taskConverter;
        this.userService = userService;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskResponse> listByDate(String userId, String date) {
        requireUser(userId);
        Map<String, String> errors = new LinkedHashMap<>();
        LocalDate taskDate = TaskFieldRules.date(date, errors);
        throwIfErrors(errors);

        List<Task> tasks = taskMapper.selectList(Wrappers.<Task>lambdaQuery()
                .eq(Task::getUserId, userId)
                .eq(Task::getTaskDate, taskDate)
                .orderByAsc(Task::getCreatedAt)
                .orderByAsc(Task::getId));
        return tasks.stream().map(taskConverter::toResponse).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskResponse create(String userId, TaskSaveRequest request) {
        requireUser(userId);
        TaskValues values = validate(request);
        LocalDateTime now = now();

        Task task = new Task();
        task.setId(UUID.randomUUID().toString());
        task.setUserId(userId);
        task.setTitle(values.title());
        task.setDurationMinutes(values.durationMinutes());
        task.setTimeType(values.timeType());
        task.setTaskDate(values.date());
        task.setEmoji(values.emoji());
        task.setIconTone(values.iconTone());
        task.setNotes(values.notes());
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

        TaskValues values = validate(request);
        LocalDateTime updatedAt = nextUpdatedAt(task.getUpdatedAt());
        LambdaUpdateWrapper<Task> updateWrapper = Wrappers.<Task>lambdaUpdate()
                .eq(Task::getId, taskId)
                .eq(Task::getUserId, userId)
                .set(Task::getTitle, values.title())
                .set(Task::getDurationMinutes, values.durationMinutes())
                .set(Task::getTimeType, values.timeType())
                .set(Task::getTaskDate, values.date())
                .set(Task::getEmoji, values.emoji())
                .set(Task::getIconTone, values.iconTone())
                .set(Task::getNotes, values.notes())
                .set(Task::getUpdatedAt, updatedAt);

        int updatedRows = taskMapper.update(null, updateWrapper);
        if (updatedRows == 0) {
            throw taskNotFound();
        }

        task.setTitle(values.title());
        task.setDurationMinutes(values.durationMinutes());
        task.setTimeType(values.timeType());
        task.setTaskDate(values.date());
        task.setEmoji(values.emoji());
        task.setIconTone(values.iconTone());
        task.setNotes(values.notes());
        task.setUpdatedAt(updatedAt);

        log.info("task updated, userId={}, taskId={}", userId, taskId);
        return taskConverter.toResponse(task);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String userId, String taskId) {
        requireUser(userId);
        int deletedRows = taskMapper.delete(Wrappers.<Task>lambdaQuery()
                .eq(Task::getId, taskId)
                .eq(Task::getUserId, userId));
        if (deletedRows == 0) {
            throw taskNotFound();
        }
        log.info("task deleted, userId={}, taskId={}", userId, taskId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public Optional<FocusTaskInfo> settleFocus(String userId, String taskId, long deltaSeconds, LocalDateTime now) {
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
        return Optional.of(new FocusTaskInfo(task.getId(), task.getDurationMinutes(),
                newFocusedSeconds, completed));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FocusTaskInfo> findFocusTask(String userId, String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return Optional.empty();
        }
        Task task = taskMapper.selectOne(Wrappers.<Task>lambdaQuery()
                .eq(Task::getId, taskId)
                .eq(Task::getUserId, userId));
        return Optional.ofNullable(task).map(this::toFocusTaskInfo);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FocusTaskSummary> findFocusTaskSummary(String userId, String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return Optional.empty();
        }
        Task task = taskMapper.selectOne(Wrappers.<Task>lambdaQuery()
                .eq(Task::getId, taskId)
                .eq(Task::getUserId, userId));
        return Optional.ofNullable(task).map(value -> new FocusTaskSummary(
                value.getId(), value.getTitle(), value.getEmoji(), value.getIconTone(),
                value.getDurationMinutes(), value.getFocusedSeconds(), value.isCompleted()));
    }

    private FocusTaskInfo toFocusTaskInfo(Task task) {
        return new FocusTaskInfo(task.getId(), task.getDurationMinutes(),
                task.getFocusedSeconds(), task.isCompleted());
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
        return taskMapper.selectOne(Wrappers.<Task>lambdaQuery()
                .eq(Task::getId, taskId)
                .eq(Task::getUserId, userId));
    }

    private TaskValues validate(TaskSaveRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        String title = TaskFieldRules.title(request == null ? null : request.title(), errors);
        Integer durationMinutes = TaskFieldRules.durationMinutes(
                request == null ? null : request.durationMinutes(), errors);
        String timeType = TaskFieldRules.timeType(request == null ? null : request.timeType(), errors);
        LocalDate date = TaskFieldRules.date(request == null ? null : request.date(), errors);
        String emoji = TaskFieldRules.emoji(request == null ? null : request.emoji(), errors);
        String iconTone = TaskFieldRules.iconTone(request == null ? null : request.iconTone(), errors);
        String notes = TaskFieldRules.notes(request == null ? null : request.notes(), errors);
        throwIfErrors(errors);

        return new TaskValues(title, durationMinutes, timeType, date, emoji, iconTone, notes);
    }

    private void throwIfErrors(Map<String, String> errors) {
        if (!errors.isEmpty()) {
            String message = errors.values().iterator().next();
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, message, errors);
        }
    }

    private BusinessException taskNotFound() {
        return new BusinessException(ErrorCode.TASK_NOT_FOUND, TASK_NOT_FOUND_MESSAGE);
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
    }

    /**
     * 每次成功 PUT 都必须刷新 updatedAt；同一毫秒内连续更新也要保证前进。
     */
    private LocalDateTime nextUpdatedAt(LocalDateTime current) {
        LocalDateTime candidate = now();
        if (!candidate.isAfter(current)) {
            return current.plusNanos(MIN_UPDATED_AT_ADVANCE_MILLIS * 1_000_000L);
        }
        return candidate;
    }

    private record TaskValues(String title,
                              int durationMinutes,
                              String timeType,
                              LocalDate date,
                              String emoji,
                              String iconTone,
                              String notes) {
    }
}
