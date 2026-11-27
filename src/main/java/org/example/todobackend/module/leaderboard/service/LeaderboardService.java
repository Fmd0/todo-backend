package org.example.todobackend.module.leaderboard.service;

import org.example.todobackend.module.leaderboard.dto.LeaderboardResponse;

/**
 * 排行榜只读查询。
 */
public interface LeaderboardService {

    /**
     * 查询当前周期的日榜或周榜；只访问 Redis，不访问数据库。
     */
    LeaderboardResponse get(String userId, String period);
}
