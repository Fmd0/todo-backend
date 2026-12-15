package org.example.todobackend.module.focus.controller;

import org.example.todobackend.common.config.SecurityConfig;
import org.example.todobackend.common.config.TimeConfig;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.focus.dto.ActiveFocusResponse;
import org.example.todobackend.module.focus.dto.FocusSessionResponse;
import org.example.todobackend.module.focus.service.FocusService;
import org.example.todobackend.module.task.dto.FocusTaskSummary;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Set;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = FocusController.class,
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
class FocusApiWebMvcTest {

    private static final String USER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final String SESSION_ID = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";
    private static final String TASK_ID = "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10";
    private static final Instant STARTED_AT = Instant.parse("2026-11-27T05:00:00Z");
    private static final Instant SERVER_TIME = Instant.parse("2026-11-27T05:10:00Z");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtTokenProvider tokenProvider;

    @MockBean
    private FocusService focusService;

    @Test
    void startWithoutTokenReturns401() throws Exception {
        mockMvc.perform(post("/api/focus-sessions/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"plannedSeconds":600}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        verify(focusService, never()).start(any(), any());
    }

    @Test
    void startFreeSessionReturns201() throws Exception {
        when(focusService.start(eq(USER_ID), any())).thenReturn(freeSession());

        mockMvc.perform(post("/api/focus-sessions/start")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"plannedSeconds":600}
                                """))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(SESSION_ID))
                .andExpect(jsonPath("$.taskId").value(nullValue()))
                .andExpect(jsonPath("$.status").value("running"))
                .andExpect(jsonPath("$.plannedSeconds").value(600))
                .andExpect(jsonPath("$.accumulatedSeconds").value(0))
                .andExpect(jsonPath("$.taskCompleted").value(false))
                .andExpect(jsonPath("$.startedAt").value("2026-11-27T05:00:00.000Z"))
                .andExpect(jsonPath("$.endedAt").value(nullValue()))
                .andExpect(jsonPath("$.endReason").value(nullValue()))
                .andExpect(jsonPath("$.serverTime").value("2026-11-27T05:10:00.000Z"))
                .andExpect(jsonPath("$.userId").doesNotExist())
                .andExpect(jsonPath("$.lastResumeAt").doesNotExist())
                .andExpect(jsonPath("$.lastHeartbeatAt").doesNotExist())
                .andExpect(jsonPath("$.pauseStartedAt").doesNotExist());
    }

    @Test
    void startTaskSessionReturns201() throws Exception {
        when(focusService.start(eq(USER_ID), any())).thenReturn(taskSession());

        mockMvc.perform(post("/api/focus-sessions/start")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"taskId":"5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10","plannedSeconds":1800}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taskId").value(TASK_ID))
                .andExpect(jsonPath("$.status").value("running"));
    }

    @Test
    void startPlannedSecondsTypeMismatchReturns422() throws Exception {
        mockMvc.perform(post("/api/focus-sessions/start")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"plannedSeconds":"600"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.plannedSeconds").value("计划时长必须是整数"));

        verify(focusService, never()).start(any(), any());
    }

    @Test
    void startValidationErrorFromServiceReturns422() throws Exception {
        when(focusService.start(eq(USER_ID), any()))
                .thenThrow(new BusinessException(ErrorCode.VALIDATION_ERROR, "自由专注时长必须在 60 到 3600 秒之间",
                        java.util.Map.of("plannedSeconds", "自由专注时长必须在 60 到 3600 秒之间")));

        mockMvc.perform(post("/api/focus-sessions/start")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"plannedSeconds":59}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.fields.plannedSeconds")
                        .value("自由专注时长必须在 60 到 3600 秒之间"));
    }

    @Test
    void activeWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/focus-sessions/active"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        verify(focusService, never()).getActive(any());
    }

    @Test
    void activeNoSessionReturns200WithNullPair() throws Exception {
        when(focusService.getActive(USER_ID)).thenReturn(new ActiveFocusResponse(null, null));

        mockMvc.perform(get("/api/focus-sessions/active")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session").value(nullValue()))
                .andExpect(jsonPath("$.task").value(nullValue()));
    }

    @Test
    void activeTaskSessionReturnsTaskSummaryAndOmitsEmptyEmoji() throws Exception {
        FocusSessionResponse session = new FocusSessionResponse(
                SESSION_ID, TASK_ID, "paused", 1800, 600, true,
                STARTED_AT, null, null, SERVER_TIME);
        FocusTaskSummary task = new FocusTaskSummary(TASK_ID, "写周报", null, "afternoon",
                30, 600, true);
        when(focusService.getActive(USER_ID)).thenReturn(new ActiveFocusResponse(session, task));

        mockMvc.perform(get("/api/focus-sessions/active")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.id").value(SESSION_ID))
                .andExpect(jsonPath("$.session.status").value("paused"))
                .andExpect(jsonPath("$.session.accumulatedSeconds").value(600))
                .andExpect(jsonPath("$.session.taskCompleted").value(true))
                .andExpect(jsonPath("$.session.serverTime").value("2026-11-27T05:10:00.000Z"))
                .andExpect(jsonPath("$.task.id").value(TASK_ID))
                .andExpect(jsonPath("$.task.title").value("写周报"))
                .andExpect(jsonPath("$.task.iconTone").value("afternoon"))
                .andExpect(jsonPath("$.task.durationMinutes").value(30))
                .andExpect(jsonPath("$.task.focusedSeconds").value(600))
                .andExpect(jsonPath("$.task.completed").value(true))
                .andExpect(jsonPath("$.task.emoji").doesNotExist())
                .andExpect(jsonPath("$.task.notes").doesNotExist())
                .andExpect(jsonPath("$.task.date").doesNotExist());
    }

    @Test
    void heartbeatReturns200() throws Exception {
        when(focusService.heartbeat(USER_ID, SESSION_ID)).thenReturn(taskSession());

        mockMvc.perform(post("/api/focus-sessions/" + SESSION_ID + "/heartbeat")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("running"))
                .andExpect(jsonPath("$.serverTime").value("2026-11-27T05:10:00.000Z"));

        verify(focusService).heartbeat(USER_ID, SESSION_ID);
    }

    @Test
    void pauseResumeTerminateCompleteReturn200() throws Exception {
        when(focusService.pause(USER_ID, SESSION_ID)).thenReturn(freeSession());
        when(focusService.resume(USER_ID, SESSION_ID)).thenReturn(freeSession());
        when(focusService.terminate(USER_ID, SESSION_ID)).thenReturn(freeSession());
        when(focusService.complete(USER_ID, SESSION_ID)).thenReturn(freeSession());

        for (String action : new String[]{"pause", "resume", "terminate", "complete"}) {
            mockMvc.perform(post("/api/focus-sessions/" + SESSION_ID + "/" + action)
                            .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(SESSION_ID));
        }
    }

    @Test
    void sessionNotFoundReturns404() throws Exception {
        when(focusService.heartbeat(USER_ID, SESSION_ID))
                .thenThrow(new BusinessException(ErrorCode.FOCUS_SESSION_NOT_FOUND, "专注会话不存在"));

        mockMvc.perform(post("/api/focus-sessions/" + SESSION_ID + "/heartbeat")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("FOCUS_SESSION_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("专注会话不存在"));
    }

    @Test
    void completeNotCompleteReturns409() throws Exception {
        when(focusService.complete(USER_ID, SESSION_ID))
                .thenThrow(new BusinessException(ErrorCode.FOCUS_NOT_COMPLETE, "专注时间未完成，请继续专注"));

        mockMvc.perform(post("/api/focus-sessions/" + SESSION_ID + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("FOCUS_NOT_COMPLETE"))
                .andExpect(jsonPath("$.error.message").value("专注时间未完成，请继续专注"));
    }

    private String bearerToken() {
        return "Bearer " + tokenProvider.issueToken(USER_ID, Set.of("USER"));
    }

    private FocusSessionResponse freeSession() {
        return new FocusSessionResponse(
                SESSION_ID, null, "running", 600, 0, false,
                STARTED_AT, null, null, SERVER_TIME);
    }

    private FocusSessionResponse taskSession() {
        return new FocusSessionResponse(
                SESSION_ID, TASK_ID, "running", 1800, 600, false,
                STARTED_AT, null, null, SERVER_TIME);
    }
}
