package org.example.todobackend.module.task.service;

import org.example.todobackend.module.task.dto.FocusTaskInfo;
import org.example.todobackend.module.task.dto.FocusTaskSummary;
import org.example.todobackend.module.task.dto.TaskResponse;
import org.example.todobackend.module.task.dto.TaskSaveRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TaskService {

    List<TaskResponse> listByDate(String userId, String date);

    TaskResponse create(String userId, TaskSaveRequest request);

    TaskResponse update(String userId, String taskId, TaskSaveRequest request);

    void delete(String userId, String taskId);

    Optional<FocusTaskInfo> settleFocus(String userId, String taskId, long deltaSeconds, LocalDateTime now);

    Optional<FocusTaskInfo> findFocusTask(String userId, String taskId);

    Optional<FocusTaskSummary> findFocusTaskSummary(String userId, String taskId);
}
