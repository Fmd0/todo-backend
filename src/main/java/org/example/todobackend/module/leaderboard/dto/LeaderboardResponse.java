package org.example.todobackend.module.leaderboard.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "LeaderboardResponse", description = "日榜或周榜")
public class LeaderboardResponse {

    @Schema(description = "周期", example = "daily")
    private String period;

    @Schema(description = "周期标签", example = "11月27日 星期五")
    private String periodLabel;

    @Schema(description = "参与人数", example = "1286")
    private int participantCount;

    @Schema(description = "前 10 名，按排名升序")
    private List<LeaderboardEntry> entries;

    @Schema(description = "当前用户完整排名；无成绩时省略", nullable = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private LeaderboardEntry currentUserEntry;

    @Schema(description = "当前用户上一名；排名第 1 或无成绩时省略", nullable = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private LeaderboardEntry currentUserPreviousEntry;
}
