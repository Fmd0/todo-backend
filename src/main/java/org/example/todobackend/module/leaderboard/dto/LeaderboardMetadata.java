package org.example.todobackend.module.leaderboard.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Redis Hash 中保存的榜单展示资料。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LeaderboardMetadata(String nickname, String avatarId) {
}
