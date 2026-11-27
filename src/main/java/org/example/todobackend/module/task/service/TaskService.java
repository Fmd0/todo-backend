package org.example.todobackend.module.task.service;

import org.example.todobackend.module.task.dto.FocusTaskInfo;
import org.example.todobackend.module.task.dto.FocusTaskSummary;
import org.example.todobackend.module.task.dto.TaskResponse;
import org.example.todobackend.module.task.dto.TaskSaveRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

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

    /**
     * 专注结算：锁定当前用户的任务行，增加专注秒数并按当前时长判断任务完成。
     *
     * <p>必须在已锁定专注会话的事务中调用；deltaSeconds 为 0 时只做存在性检查与锁定，
     * 不写任务。任务不存在或不属于当前用户时返回空。</p>
     */
    Optional<FocusTaskInfo> settleFocus(String userId, String taskId, long deltaSeconds, LocalDateTime now);

    /**
     * 读取当前用户任务快照，不锁定任务、不修改数据；供终态会话响应展示 taskCompleted。
     */
    Optional<FocusTaskInfo> findFocusTask(String userId, String taskId);

    /**
     * 读取活跃专注查询所需的只读任务摘要；不锁定、不修改任务。
     */
    Optional<FocusTaskSummary> findFocusTaskSummary(String userId, String taskId);
}
