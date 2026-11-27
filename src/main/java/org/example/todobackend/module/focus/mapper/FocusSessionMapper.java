package org.example.todobackend.module.focus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.todobackend.module.focus.entity.FocusSession;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 专注会话 Mapper。
 */
public interface FocusSessionMapper extends BaseMapper<FocusSession> {

    /**
     * 操作已有会话时锁定会话行；调用方必须遵守锁顺序。
     */
    @Select("""
            SELECT id, user_id, task_id, status, planned_seconds, accumulated_seconds,
                   started_at, last_resume_at, last_heartbeat_at, pause_started_at, ended_at, end_reason
            FROM focus_sessions
            WHERE id = #{id}
            FOR UPDATE
            """)
    FocusSession selectByIdForUpdate(@Param("id") String id);

    /**
     * 查找仍为 running 且心跳时间严格早于阈值的候选会话。
     */
    @Select("""
            SELECT id
            FROM focus_sessions
            WHERE status = 'running'
              AND last_heartbeat_at < #{threshold}
            ORDER BY last_heartbeat_at
            LIMIT #{limit}
            """)
    List<String> selectTimedOutSessionIds(@Param("threshold") LocalDateTime threshold,
                                          @Param("limit") int limit);
}
