package org.example.todobackend.module.leaderboard.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.leaderboard.dto.LeaderboardResponse;
import org.example.todobackend.module.leaderboard.service.LeaderboardService;
import org.example.todobackend.security.jwt.JwtPrincipal;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 排行榜只读接口。当前用户只由访问令牌确定。
 */
@RestController
@RequestMapping(path = "/api/leaderboard", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "排行榜", description = "当前日榜/周榜与当前用户排名")
@SecurityRequirement(name = "bearerAuth")
public class LeaderboardController {

    private final LeaderboardService leaderboardService;

    public LeaderboardController(LeaderboardService leaderboardService) {
        this.leaderboardService = leaderboardService;
    }

    @Operation(summary = "获取排行榜", description = "period 默认为 daily；只读取当前周期 Redis 缓存")
    @GetMapping
    public LeaderboardResponse get(
            @AuthenticationPrincipal JwtPrincipal principal,
            @Parameter(description = "daily 或 weekly", example = "daily")
            @RequestParam(value = "period", defaultValue = "daily") String period) {
        return leaderboardService.get(userIdOf(principal), period);
    }

    private String userIdOf(JwtPrincipal principal) {
        if (principal == null || principal.userId() == null || principal.userId().isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.message());
        }
        return principal.userId();
    }
}
