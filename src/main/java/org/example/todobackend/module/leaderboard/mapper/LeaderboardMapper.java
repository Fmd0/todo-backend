package org.example.todobackend.module.leaderboard.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

public interface LeaderboardMapper {

    @Select("""
        SELECT fs.user_id,
               SUM(fs.accumulated_seconds) AS focus_seconds,
               MAX(COALESCE(fs.ended_at, fs.last_heartbeat_at)) AS tie_at,
               u.nickname,
               u.avatar_id
        FROM focus_sessions fs
        JOIN users u ON u.id = fs.user_id
        WHERE fs.started_at >= #{start}
          AND fs.started_at < #{end}
          AND fs.accumulated_seconds > 0
        GROUP BY fs.user_id, u.nickname, u.avatar_id
        HAVING SUM(fs.accumulated_seconds) >= 60
        """)
    List<LeaderboardAggregate> aggregate(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
}
