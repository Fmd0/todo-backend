package org.example.todobackend.module.task.controller;

import org.example.todobackend.common.config.SecurityConfig;
import org.example.todobackend.common.config.TimeConfig;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.task.dto.TaskResponse;
import org.example.todobackend.module.task.dto.TaskSaveRequest;
import org.example.todobackend.module.task.service.TaskService;
import org.example.todobackend.security.handler.RestAccessDeniedHandler;
import org.example.todobackend.security.handler.RestAuthenticationEntryPoint;
import org.example.todobackend.security.jwt.JwtTokenProvider;
import org.example.todobackend.support.AopTestConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = TaskController.class,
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
class TaskApiWebMvcTest {

    private static final String USER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final String TASK_ID = "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10";
    private static final Instant CREATED_AT = Instant.parse("2026-11-25T01:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-11-25T01:10:00Z");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtTokenProvider tokenProvider;

    @MockBean
    private TaskService taskService;

    @Test
    void listWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/tasks").param("date", "2026-11-25"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.error.message").value("登录已失效，请重新登录"));

        verify(taskService, never()).listByDate(any(), any());
    }

    @Test
    void listReturnsTaskArrayWithoutOptionalNullsOrOwnership() throws Exception {
        when(taskService.listByDate(USER_ID, "2026-11-25"))
                .thenReturn(List.of(taskResponse(false, false, 0)));

        mockMvc.perform(get("/api/tasks")
                        .param("date", "2026-11-25")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(TASK_ID))
                .andExpect(jsonPath("$[0].title").value("写周报"))
                .andExpect(jsonPath("$[0].durationMinutes").value(30))
                .andExpect(jsonPath("$[0].timeType").value("afternoon"))
                .andExpect(jsonPath("$[0].date").value("2026-11-25"))
                .andExpect(jsonPath("$[0].emoji").doesNotExist())
                .andExpect(jsonPath("$[0].notes").doesNotExist())
                .andExpect(jsonPath("$[0].iconTone").value("neutral"))
                .andExpect(jsonPath("$[0].completed").value(false))
                .andExpect(jsonPath("$[0].focusedSeconds").value(0))
                .andExpect(jsonPath("$[0].createdAt").value("2026-11-25T01:00:00.000Z"))
                .andExpect(jsonPath("$[0].updatedAt").value("2026-11-25T01:10:00.000Z"))
                .andExpect(jsonPath("$[0].userId").doesNotExist())
                .andExpect(jsonPath("$[0].user_id").doesNotExist());
    }

    @Test
    void listMissingDateReturns422BeforeService() throws Exception {
        mockMvc.perform(get("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.date").value("请选择任务日期"));

        verify(taskService, never()).listByDate(any(), any());
    }

    @Test
    void listInvalidDateReturns422BeforeService() throws Exception {
        mockMvc.perform(get("/api/tasks")
                        .param("date", "2026/11/25")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.date").value("任务日期格式不正确"));

        verify(taskService, never()).listByDate(any(), any());
    }

    @Test
    void createReturns201AndIgnoresServerControlledFields() throws Exception {
        when(taskService.create(eq(USER_ID), any())).thenReturn(taskResponse(true, false, 0));

        mockMvc.perform(post("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "写周报",
                                  "durationMinutes": 30,
                                  "timeType": "afternoon",
                                  "date": "2026-11-25",
                                  "emoji": "📝",
                                  "iconTone": "afternoon",
                                  "notes": "先整理数据",
                                  "userId": "other",
                                  "user_id": "other",
                                  "owner": "other",
                                  "id": "other",
                                  "completed": true,
                                  "focusedSeconds": 999,
                                  "createdAt": "2020-01-01T00:00:00.000Z",
                                  "updatedAt": "2020-01-01T00:00:00.000Z"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(TASK_ID))
                .andExpect(jsonPath("$.emoji").value("📝"))
                .andExpect(jsonPath("$.notes").value("先整理数据"))
                .andExpect(jsonPath("$.userId").doesNotExist())
                .andExpect(jsonPath("$.user_id").doesNotExist());

        ArgumentCaptor<TaskSaveRequest> requestCaptor = ArgumentCaptor.forClass(TaskSaveRequest.class);
        verify(taskService).create(eq(USER_ID), requestCaptor.capture());
        TaskSaveRequest request = requestCaptor.getValue();
        assertThat(request.getTitle()).isEqualTo("写周报");
        assertThat(request.getDurationMinutes()).isEqualTo(30);
        assertThat(request.getTimeType()).isEqualTo("afternoon");
        assertThat(request.getDate()).isEqualTo("2026-11-25");
        assertThat(request.getEmoji()).isEqualTo("📝");
        assertThat(request.getIconTone()).isEqualTo("afternoon");
        assertThat(request.getNotes()).isEqualTo("先整理数据");
    }

    @Test
    void createWithStringDurationReturns422() throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"写周报","durationMinutes":"30","timeType":"afternoon","date":"2026-11-25"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.durationMinutes").value("专注时长必须是整数"));

        verify(taskService, never()).create(any(), any());
    }

    @Test
    void createWithFloatDurationReturns422() throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"写周报","durationMinutes":30.5,"timeType":"afternoon","date":"2026-11-25"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.fields.durationMinutes").value("专注时长必须是整数"));

        verify(taskService, never()).create(any(), any());
    }

    @Test
    void createEmptyBodyReturns422() throws Exception {
        when(taskService.create(USER_ID, null)).thenThrow(new BusinessException(
                ErrorCode.VALIDATION_ERROR, "任务标题不能为空", Map.of("title", "任务标题不能为空")));

        mockMvc.perform(post("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.fields.title").value("任务标题不能为空"));
    }

    @Test
    void createBlankTitleReturns422BeforeService() throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"   ","durationMinutes":30,"timeType":"afternoon","date":"2026-11-25"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.fields.title").value("任务标题不能为空"));

        verify(taskService, never()).create(any(), any());
    }

    @Test
    void createOutOfRangeDurationReturns422BeforeService() throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"写周报","durationMinutes":6000,"timeType":"afternoon","date":"2026-11-25"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.fields.durationMinutes")
                        .value("专注时长必须在 1 到 5999 分钟之间"));

        verify(taskService, never()).create(any(), any());
    }

    @Test
    void createInvalidDateReturns422BeforeService() throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"写周报","durationMinutes":30,"timeType":"afternoon","date":"2026/11/25"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.fields.date").value("任务日期格式不正确"));

        verify(taskService, never()).create(any(), any());
    }

    @Test
    void calendarInvalidDateMapsTo422() throws Exception {
        when(taskService.create(eq(USER_ID), any()))
                .thenThrow(new DateTimeParseException("bad date", "2026-02-30", 0));

        mockMvc.perform(post("/api/tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"写周报","durationMinutes":30,"timeType":"afternoon","date":"2026-02-30"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.date").value("任务日期格式不正确"));
    }

    @Test
    void updateReturns200AndAcceptsOmittedOptionals() throws Exception {
        when(taskService.update(eq(USER_ID), eq(TASK_ID), any())).thenReturn(taskResponse(false, true, 600));

        mockMvc.perform(put("/api/tasks/" + TASK_ID)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"写周报","durationMinutes":45,"timeType":"evening","date":"2026-11-26"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.focusedSeconds").value(600))
                .andExpect(jsonPath("$.emoji").doesNotExist())
                .andExpect(jsonPath("$.notes").doesNotExist());

        ArgumentCaptor<TaskSaveRequest> requestCaptor = ArgumentCaptor.forClass(TaskSaveRequest.class);
        verify(taskService).update(eq(USER_ID), eq(TASK_ID), requestCaptor.capture());
        assertThat(requestCaptor.getValue().getEmoji()).isNull();
        assertThat(requestCaptor.getValue().getIconTone()).isNull();
        assertThat(requestCaptor.getValue().getNotes()).isNull();
    }

    @Test
    void updateNotFoundReturns404() throws Exception {
        when(taskService.update(eq(USER_ID), eq(TASK_ID), any()))
                .thenThrow(new BusinessException(ErrorCode.TASK_NOT_FOUND, "任务不存在"));

        mockMvc.perform(put("/api/tasks/" + TASK_ID)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"写周报","durationMinutes":30,"timeType":"afternoon","date":"2026-11-25"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("TASK_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("任务不存在"));
    }

    @Test
    void putWithoutTokenReturns401() throws Exception {
        mockMvc.perform(put("/api/tasks/" + TASK_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"写周报","durationMinutes":30,"timeType":"afternoon","date":"2026-11-25"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void deleteReturns204WithoutBody() throws Exception {
        mockMvc.perform(delete("/api/tasks/" + TASK_ID)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(taskService).delete(USER_ID, TASK_ID);
    }

    @Test
    void deleteTaskInActiveFocusReturns409() throws Exception {
        org.mockito.Mockito.doThrow(new BusinessException(
                        ErrorCode.TASK_IN_ACTIVE_FOCUS, "任务正在专注中，无法删除"))
                .when(taskService).delete(USER_ID, TASK_ID);

        mockMvc.perform(delete("/api/tasks/" + TASK_ID)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("TASK_IN_ACTIVE_FOCUS"))
                .andExpect(jsonPath("$.error.message").value("任务正在专注中，无法删除"));
    }

    @Test
    void deleteNotFoundReturns404() throws Exception {
        org.mockito.Mockito.doThrow(new BusinessException(ErrorCode.TASK_NOT_FOUND, "任务不存在"))
                .when(taskService).delete(USER_ID, TASK_ID);

        mockMvc.perform(delete("/api/tasks/" + TASK_ID)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("TASK_NOT_FOUND"));
    }

    private String bearerToken() {
        return "Bearer " + tokenProvider.issueToken(USER_ID, Set.of("USER"));
    }

    private TaskResponse taskResponse(boolean withOptionals, boolean completed, long focusedSeconds) {
        return new TaskResponse(
                TASK_ID,
                "写周报",
                30,
                "afternoon",
                "2026-11-25",
                withOptionals ? "📝" : null,
                "neutral",
                withOptionals ? "先整理数据" : null,
                completed,
                focusedSeconds,
                CREATED_AT,
                UPDATED_AT);
    }
}
