package org.example.todobackend.module.task.service;

import org.example.todobackend.module.task.dto.TaskResponse;
import org.example.todobackend.module.task.dto.TaskSaveRequest;

import java.util.List;

/**
 * 任务模块业务接口。
 */
public interface TaskService {

    /**
     * 查询当前用户某一天的全部任务，按 createdAt、id 升序。
     */
    List<TaskResponse> listByDate(String userId, String date);

    /**
     * 为当前用户新增任务。
     */
    TaskResponse create(String userId, TaskSaveRequest request);

    /**
     * 全量更新当前用户的某个任务可编辑字段。
     */
    TaskResponse update(String userId, String taskId, TaskSaveRequest request);

    /**
     * 物理删除当前用户的某个任务。
     */
    void delete(String userId, String taskId);
}
