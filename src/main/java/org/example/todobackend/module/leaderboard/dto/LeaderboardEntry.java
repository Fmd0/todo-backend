package org.example.todobackend.module.leaderboard.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 排行榜条目。
 */
@Schema(name = "LeaderboardEntry", description = "排行榜条目")
public record LeaderboardEntry(

        @Schema(description = "用户 ID", example = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d")
        String userId,

        @Schema(description = "排名，从 1 开始", example = "1")
        int rank,

        @Schema(description = "昵称", example = "小满")
        String nickname,

        @Schema(description = "头像 ID", example = "fox")
        String avatarId,

        @Schema(description = "周期内专注秒数", example = "18720")
        long focusSeconds,

        @Schema(description = "周期内专注分钟数", example = "312")
        long focusMinutes,

        @Schema(description = "是否为当前登录用户", example = "false")
        boolean isCurrentUser) {
}
