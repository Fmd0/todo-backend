package org.example.todobackend.module.focus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.todobackend.module.focus.entity.FocusSession;

import java.time.LocalDateTime;
import java.util.List;

public interface FocusSessionMapper extends BaseMapper<FocusSession> {

    @Select("""
        SELECT id, user_id, task_id, status, planned_seconds, accumulated_seconds,
               started_at, last_resume_at, last_heartbeat_at, pause_started_at, ended_at, end_reason
        FROM focus_sessions
        WHERE id = #{id}
        FOR UPDATE
        """)
        // 调用方必须先锁用户行，再锁会话行。
    FocusSession selectByIdForUpdate(@Param("id") String id);

    @Select("""
        SELECT id
        FROM focus_sessions
        WHERE status = 'running'
          AND last_heartbeat_at < #{threshold}
        ORDER BY last_heartbeat_at
        """)
    List<String> selectTimedOutSessionIds(@Param("threshold") LocalDateTime threshold);

    @Select("""
        SELECT EXISTS(
            SELECT 1
            FROM focus_sessions
            WHERE user_id = #{userId}
              AND task_id = #{taskId}
              AND status IN ('running', 'paused')
        )
        """)
    boolean existsActiveByTask(@Param("userId") String userId, @Param("taskId") String taskId);
}
