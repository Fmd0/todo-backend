package org.example.todobackend.module.leaderboard.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "LeaderboardEntry", description = "排行榜条目")
public class LeaderboardEntry {

    @Schema(description = "用户 ID", example = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d")
    private String userId;

    @Schema(description = "排名，从 1 开始", example = "1")
    private int rank;

    @Schema(description = "昵称", example = "小满")
    private String nickname;

    @Schema(description = "头像 ID", example = "fox")
    private String avatarId;

    @Schema(description = "周期内专注秒数", example = "18720")
    private long focusSeconds;

    @Schema(description = "周期内专注分钟数", example = "312")
    private long focusMinutes;

    @Schema(description = "是否为当前登录用户", example = "false")
    @JsonProperty("isCurrentUser")
    private boolean isCurrentUser;

    @JsonProperty("isCurrentUser")
    public boolean isCurrentUser() {
        return isCurrentUser;
    }
}
