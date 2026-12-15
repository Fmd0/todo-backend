package org.example.todobackend.module.focus.controller;

import org.example.todobackend.common.config.SecurityConfig;
import org.example.todobackend.common.config.TimeConfig;
import org.example.todobackend.module.focus.dto.DailyFocusDay;
import org.example.todobackend.module.focus.dto.FocusStreakResponse;
import org.example.todobackend.module.focus.dto.WeeklyFocusStatsResponse;
import org.example.todobackend.module.focus.service.FocusStatsService;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = FocusStatsController.class,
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
class FocusStatsApiWebMvcTest {

    private static final String USER_ID = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtTokenProvider tokenProvider;

    @MockBean
    private FocusStatsService focusStatsService;

    @Test
    void withoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/users/me/focus-stats/weekly"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        verify(focusStatsService, never()).getWeekly(any());
    }

    @Test
    void weeklyStatsReturnsSevenDays() throws Exception {
        List<DailyFocusDay> days = List.of(
                new DailyFocusDay(LocalDate.of(2026, 11, 23), 1800, 30),
                new DailyFocusDay(LocalDate.of(2026, 11, 24), 0, 0),
                new DailyFocusDay(LocalDate.of(2026, 11, 25), 0, 0),
                new DailyFocusDay(LocalDate.of(2026, 11, 26), 0, 0),
                new DailyFocusDay(LocalDate.of(2026, 11, 27), 0, 0),
                new DailyFocusDay(LocalDate.of(2026, 11, 28), 0, 0),
                new DailyFocusDay(LocalDate.of(2026, 11, 29), 0, 0));
        when(focusStatsService.getWeekly(USER_ID)).thenReturn(new WeeklyFocusStatsResponse(
                LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 29),
                1800, 30, 900, days));

        mockMvc.perform(get("/api/users/me/focus-stats/weekly")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weekStart").value("2026-11-23"))
                .andExpect(jsonPath("$.weekEnd").value("2026-11-29"))
                .andExpect(jsonPath("$.totalSeconds").value(1800))
                .andExpect(jsonPath("$.totalMinutes").value(30))
                .andExpect(jsonPath("$.previousWeekTotalSeconds").value(900))
                .andExpect(jsonPath("$.days.length()").value(7))
                .andExpect(jsonPath("$.days[0].date").value("2026-11-23"))
                .andExpect(jsonPath("$.days[0].focusSeconds").value(1800));
    }

    @Test
    void streakReturnsTodayFields() throws Exception {
        when(focusStatsService.getStreak(USER_ID)).thenReturn(new FocusStreakResponse(
                12, LocalDate.of(2026, 11, 26), 300, true, 120));

        mockMvc.perform(get("/api/users/me/focus-streak")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStreakDays").value(12))
                .andExpect(jsonPath("$.lastQualifiedDate").value("2026-11-26"))
                .andExpect(jsonPath("$.todayFocusSeconds").value(300))
                .andExpect(jsonPath("$.todayQualified").value(true))
                .andExpect(jsonPath("$.todayTargetSeconds").value(120));
    }

    private String bearerToken() {
        return "Bearer " + tokenProvider.issueToken(USER_ID, Set.of("USER"));
    }
}
