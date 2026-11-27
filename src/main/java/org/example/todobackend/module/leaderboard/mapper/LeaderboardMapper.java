package org.example.todobackend.module.leaderboard.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 排行榜聚合查询；不修改任何表。
 */
public interface LeaderboardMapper {

    /**
     * 汇总周期内所有状态会话的专注秒数，关联用户展示资料。
     * 不筛选 status；任务专注与自由专注都计入。
     */
    @Select("""
            SELECT fs.user_id,
                   SUM(fs.accumulated_seconds) AS focus_seconds,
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
    List<LeaderboardAggregate> aggregate(@Param("start") LocalDateTime start,
                                          @Param("end") LocalDateTime end);
}
