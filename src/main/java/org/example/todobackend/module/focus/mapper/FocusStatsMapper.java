package org.example.todobackend.module.focus.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 个人专注统计查询；所有状态会话都计入，按 started_at 归属日期。
 */
public interface FocusStatsMapper {

    @Select("""
            SELECT DATE(DATE_ADD(started_at, INTERVAL 8 HOUR)) AS focus_date,
                   CAST(COALESCE(SUM(accumulated_seconds), 0) AS SIGNED) AS focus_seconds
            FROM focus_sessions
            WHERE user_id = #{userId}
              AND started_at >= #{start}
              AND started_at < #{end}
            GROUP BY DATE(DATE_ADD(started_at, INTERVAL 8 HOUR))
            """)
    List<DailyFocusAggregate> sumDaily(@Param("userId") String userId,
                                       @Param("start") LocalDateTime start,
                                       @Param("end") LocalDateTime end);

    @Select("""
            SELECT CAST(COALESCE(SUM(accumulated_seconds), 0) AS SIGNED)
            FROM focus_sessions
            WHERE user_id = #{userId}
              AND started_at >= #{start}
              AND started_at < #{end}
            """)
    Long sumSeconds(@Param("userId") String userId,
                    @Param("start") LocalDateTime start,
                    @Param("end") LocalDateTime end);
}
