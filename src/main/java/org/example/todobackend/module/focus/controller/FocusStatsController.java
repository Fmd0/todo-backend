package org.example.todobackend.module.focus.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.focus.dto.FocusStreakResponse;
import org.example.todobackend.module.focus.dto.WeeklyFocusStatsResponse;
import org.example.todobackend.module.focus.service.FocusStatsService;
import org.example.todobackend.security.jwt.JwtPrincipal;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个人专注统计接口。
 */
@RestController
@RequestMapping(path = "/api/users/me", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "个人专注", description = "近一周专注统计与连续专注天数")
@SecurityRequirement(name = "bearerAuth")
public class FocusStatsController {

    private final FocusStatsService focusStatsService;

    public FocusStatsController(FocusStatsService focusStatsService) {
        this.focusStatsService = focusStatsService;
    }

    @Operation(summary = "获取当前自然周专注统计")
    @GetMapping("/focus-stats/weekly")
    public WeeklyFocusStatsResponse weekly(@AuthenticationPrincipal JwtPrincipal principal) {
        return focusStatsService.getWeekly(userIdOf(principal));
    }

    @Operation(summary = "获取有效连续专注天数")
    @GetMapping("/focus-streak")
    public FocusStreakResponse streak(@AuthenticationPrincipal JwtPrincipal principal) {
        return focusStatsService.getStreak(userIdOf(principal));
    }

    private String userIdOf(JwtPrincipal principal) {
        if (principal == null || principal.userId() == null || principal.userId().isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.message());
        }
        return principal.userId();
    }
}
