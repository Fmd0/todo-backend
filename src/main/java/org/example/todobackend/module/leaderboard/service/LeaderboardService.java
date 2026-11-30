package org.example.todobackend.module.leaderboard.service;

import org.example.todobackend.module.leaderboard.dto.LeaderboardResponse;

public interface LeaderboardService {

    LeaderboardResponse get(String userId, String period);
}
