package org.example.todobackend.module.task.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.todobackend.module.task.entity.Task;

/**
 * 任务表 Mapper。
 */
public interface TaskMapper extends BaseMapper<Task> {

    /**
     * 专注结算时锁定任务行。调用方必须先锁定会话行，遵守全局锁顺序。
     */
    @Select("""
            SELECT id, user_id, title, duration_minutes, time_type, task_date, emoji, icon_tone,
                   notes, completed, focused_seconds, created_at, updated_at
            FROM tasks
            WHERE id = #{taskId} AND user_id = #{userId}
            FOR UPDATE
            """)
    Task selectForFocusUpdate(@Param("taskId") String taskId, @Param("userId") String userId);
}
