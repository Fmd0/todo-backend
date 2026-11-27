package org.example.todobackend.module.leaderboard.service;

/**
 * 排行榜缓存刷新。日榜与周榜各自独立执行。
 */
public interface LeaderboardRefreshService {

    void refreshDaily();

    void refreshWeekly();
}
