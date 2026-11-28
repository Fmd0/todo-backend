package org.example.todobackend.module.focus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.example.todobackend.module.focus.entity.FocusOutbox;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 专注奖励 outbox Mapper。
 */
public interface FocusOutboxMapper extends BaseMapper<FocusOutbox> {

    @Select("""
            SELECT event_id, user_id, session_id, task_id, delta_seconds, accumulated_seconds,
                   cause, settled_at, status, attempts, created_at, sent_at
            FROM focus_outbox
            WHERE status = 'pending'
            ORDER BY created_at ASC, event_id ASC
            LIMIT #{limit}
            """)
    List<FocusOutbox> selectPending(@Param("limit") int limit);

    @Update("""
            UPDATE focus_outbox
            SET status = 'sent', sent_at = #{sentAt}
            WHERE event_id = #{eventId} AND status = 'pending'
            """)
    int markSent(@Param("eventId") String eventId, @Param("sentAt") LocalDateTime sentAt);

    @Update("UPDATE focus_outbox SET attempts = attempts + 1 WHERE event_id = #{eventId}")
    int incrementAttempts(@Param("eventId") String eventId);

    @Delete("DELETE FROM focus_outbox WHERE status = 'sent' AND sent_at < #{before}")
    int deleteSentBefore(@Param("before") LocalDateTime before);
}
