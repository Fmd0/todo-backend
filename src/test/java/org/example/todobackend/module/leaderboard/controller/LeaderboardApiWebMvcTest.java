package org.example.todobackend.module.leaderboard.controller;

import org.example.todobackend.common.config.SecurityConfig;
import org.example.todobackend.common.config.TimeConfig;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.leaderboard.dto.LeaderboardEntry;
import org.example.todobackend.module.leaderboard.dto.LeaderboardResponse;
import org.example.todobackend.module.leaderboard.service.LeaderboardService;
import org.example.todobackend.security.handler.RestAccessDeniedHandler;
import org.example.todobackend.security.handler.RestAuthenticationEntryPoint;
import org.example.todobackend.security.jwt.JwtTokenProvider;
import org.example.todobackend.support.AopTestConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = LeaderboardController.class,
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@ActiveProfiles("test")
@Import({
        SecurityConfig.class,
        AopTestConfig.class,
        TimeConfig.class,
        JwtTokenProvider.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class LeaderboardApiWebMvcTest {

    private static final String USER_ID = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtTokenProvider tokenProvider;

    @MockBean
    private LeaderboardService leaderboardService;

    @Test
    void withoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/leaderboard"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        verify(leaderboardService, never()).get(any(), any());
    }

    @Test
    void defaultPeriodIsDailyAndEmptyBoardIs200() throws Exception {
        when(leaderboardService.get(USER_ID, "daily"))
                .thenReturn(new LeaderboardResponse("daily", "11月27日 星期五",
                        0, List.of(), null, null));

        mockMvc.perform(get("/api/leaderboard")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("daily"))
                .andExpect(jsonPath("$.periodLabel").value("11月27日 星期五"))
                .andExpect(jsonPath("$.participantCount").value(0))
                .andExpect(jsonPath("$.entries").isEmpty())
                .andExpect(jsonPath("$.currentUserEntry").doesNotExist())
                .andExpect(jsonPath("$.currentUserPreviousEntry").doesNotExist());
    }

    @Test
    void weeklyPeriodIsForwarded() throws Exception {
        when(leaderboardService.get(USER_ID, "weekly"))
                .thenReturn(new LeaderboardResponse("weekly", "11月23日 - 11月29日",
                        0, List.of(), null, null));

        mockMvc.perform(get("/api/leaderboard").param("period", "weekly")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("weekly"))
                .andExpect(jsonPath("$.periodLabel").value("11月23日 - 11月29日"));
    }

    @Test
    void fullBoardReturnsEntriesCurrentAndPrevious() throws Exception {
        LeaderboardEntry first = new LeaderboardEntry("u1", 1, "小满", "fox", 18720, 312, false);
        LeaderboardEntry current = new LeaderboardEntry(USER_ID, 12, "小章鱼", "octopus", 7920, 132, true);
        LeaderboardEntry previous = new LeaderboardEntry("u5", 11, "阿北", "penguin", 8280, 138, false);
        when(leaderboardService.get(USER_ID, "daily"))
                .thenReturn(new LeaderboardResponse("daily", "11月27日 星期五",
                        1286, List.of(first), current, previous));

        mockMvc.perform(get("/api/leaderboard")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participantCount").value(1286))
                .andExpect(jsonPath("$.entries[0].userId").value("u1"))
                .andExpect(jsonPath("$.entries[0].rank").value(1))
                .andExpect(jsonPath("$.entries[0].nickname").value("小满"))
                .andExpect(jsonPath("$.entries[0].avatarId").value("fox"))
                .andExpect(jsonPath("$.entries[0].focusSeconds").value(18720))
                .andExpect(jsonPath("$.entries[0].focusMinutes").value(312))
                .andExpect(jsonPath("$.entries[0].isCurrentUser").value(false))
                .andExpect(jsonPath("$.currentUserEntry.rank").value(12))
                .andExpect(jsonPath("$.currentUserEntry.isCurrentUser").value(true))
                .andExpect(jsonPath("$.currentUserPreviousEntry.rank").value(11))
                .andExpect(jsonPath("$.entries[0].username").doesNotExist())
                .andExpect(jsonPath("$.entries[0].points").doesNotExist());
    }

    @Test
    void invalidPeriodReturns422() throws Exception {
        when(leaderboardService.get(USER_ID, "monthly"))
                .thenThrow(new BusinessException(ErrorCode.VALIDATION_ERROR,
                        "period 必须是 daily 或 weekly",
                        java.util.Map.of("period", "period 必须是 daily 或 weekly")));

        mockMvc.perform(get("/api/leaderboard").param("period", "monthly")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.period").value("period 必须是 daily 或 weekly"));
    }

    @Test
    void redisFailureReturns503() throws Exception {
        when(leaderboardService.get(USER_ID, "daily"))
                .thenThrow(new BusinessException(ErrorCode.LEADERBOARD_UNAVAILABLE,
                        "排行榜暂不可用，请稍后重试"));

        mockMvc.perform(get("/api/leaderboard")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("LEADERBOARD_UNAVAILABLE"))
                .andExpect(jsonPath("$.error.message").value("排行榜暂不可用，请稍后重试"));
    }

    private String bearerToken() {
        return "Bearer " + tokenProvider.issueToken(USER_ID, Set.of("USER"));
    }
}
