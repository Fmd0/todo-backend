package org.example.todobackend.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.example.todobackend.module.focus.service.FocusTimeoutService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "RUN_INTEGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class FocusApiIntegrationTest {

    private static final MySQLContainer<?> MYSQL = startContainer();

    private static MySQLContainer<?> startContainer() {
        if (!"true".equalsIgnoreCase(System.getenv("RUN_INTEGRATION_TESTS"))) {
            return null;
        }
        MySQLContainer<?> container = new MySQLContainer<>("mysql:8.4")
                .withDatabaseName("todo_backend")
                .withUsername("todo_test")
                .withPassword(UUID.randomUUID().toString());
        container.start();
        return container;
    }

    @AfterAll
    static void stopContainer() {
        if (MYSQL != null) {
            MYSQL.stop();
        }
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FocusTimeoutService focusTimeoutService;

    @Test
    void taskFocusFlowSettlesAndUpdatesTask() {
        Auth auth = register();
        TaskFixture task = createTask(auth.getToken(), 30);

        JsonNode started = start(auth.getToken(), Map.of(
                "taskId", task.getId(),
                "plannedSeconds", 600));
        assertThat(started.path("status").asText()).isEqualTo("running");
        assertThat(started.path("accumulatedSeconds").asInt()).isZero();
        String sessionId = started.path("id").asText();

        backdateSession(sessionId, 100);
        JsonNode heartbeat = action(auth.getToken(), sessionId, "heartbeat");
        assertThat(heartbeat.path("status").asText()).isEqualTo("running");
        assertThat(heartbeat.path("accumulatedSeconds").asInt()).isBetween(100, 180);
        assertThat(heartbeat.path("serverTime").asText()).endsWith("Z");

        long focused = jdbcTemplate.queryForObject(
                "SELECT focused_seconds FROM tasks WHERE id = ?", Long.class, task.getId());
        assertThat(focused).isBetween(100L, 180L);
        boolean completed = jdbcTemplate.queryForObject(
                "SELECT completed FROM tasks WHERE id = ?", Boolean.class, task.getId());
        assertThat(completed).isFalse();

        backdateSession(sessionId, 5);
        JsonNode paused = action(auth.getToken(), sessionId, "pause");
        assertThat(paused.path("status").asText()).isEqualTo("paused");
        assertThat(pointerCount(auth.getUserId())).isEqualTo(1);

        JsonNode resumed = action(auth.getToken(), sessionId, "resume");
        assertThat(resumed.path("status").asText()).isEqualTo("running");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT IFNULL(pause_started_at, 'NULL') FROM focus_sessions WHERE id = ?",
                String.class, sessionId)).isEqualTo("NULL");

        JsonNode terminated = action(auth.getToken(), sessionId, "terminate");
        assertThat(terminated.path("status").asText()).isEqualTo("terminated");
        assertThat(terminated.path("endReason").asText()).isEqualTo("user_terminated");
        assertThat(pointerCount(auth.getUserId())).isZero();
        assertThat(terminated.has("userId")).isFalse();
        assertThat(terminated.has("lastResumeAt")).isFalse();
        assertThat(terminated.has("lastHeartbeatAt")).isFalse();
        assertThat(terminated.has("pauseStartedAt")).isFalse();
    }

    @Test
    void completeUsesToleranceAndTaskCompletionIsIndependent() {
        Auth auth = register();
        TaskFixture task = createTask(auth.getToken(), 30);
        JsonNode started = start(auth.getToken(), Map.of(
                "taskId", task.getId(),
                "plannedSeconds", 100));
        String sessionId = started.path("id").asText();
        backdateSession(sessionId, 98);

        JsonNode completed = action(auth.getToken(), sessionId, "complete");
        assertThat(completed.path("status").asText()).isEqualTo("completed");
        assertThat(completed.path("endReason").asText()).isEqualTo("normal");
        assertThat(completed.path("taskCompleted").asBoolean()).isFalse();
        assertThat(pointerCount(auth.getUserId())).isZero();
        long focused = jdbcTemplate.queryForObject(
                "SELECT focused_seconds FROM tasks WHERE id = ?", Long.class, task.getId());
        assertThat(focused).isBetween(98L, 100L);
        boolean taskCompleted = jdbcTemplate.queryForObject(
                "SELECT completed FROM tasks WHERE id = ?", Boolean.class, task.getId());
        assertThat(taskCompleted).isFalse();
    }

    @Test
    void startCreatesNewSessionAndTerminatesOldOne() {
        Auth auth = register();
        JsonNode first = start(auth.getToken(), Map.of("plannedSeconds", 60));
        String oldSessionId = first.path("id").asText();

        JsonNode second = start(auth.getToken(), Map.of("plannedSeconds", 60));
        String newSessionId = second.path("id").asText();

        assertThat(newSessionId).isNotEqualTo(oldSessionId);
        assertThat(pointerCount(auth.getUserId())).isEqualTo(1);
        assertThat(focusStatus(oldSessionId)).isEqualTo("terminated");
        assertThat(focusEndReason(oldSessionId)).isEqualTo("new_session");
        assertThat(focusStatus(newSessionId)).isEqualTo("running");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT session_id FROM user_active_focus WHERE user_id = ?", String.class, auth.getUserId()))
                .isEqualTo(newSessionId);
    }

    @Test
    void taskDeletionIsRejectedWhileSessionIsActive() {
        Auth auth = register();
        TaskFixture task = createTask(auth.getToken(), 30);
        JsonNode started = start(auth.getToken(), Map.of(
                "taskId", task.getId(),
                "plannedSeconds", 60));
        String sessionId = started.path("id").asText();

        ResponseEntity<JsonNode> rejected = deleteTask(auth.getToken(), task.getId());
        assertThat(rejected.getStatusCode().value()).isEqualTo(409);
        assertThat(rejected.getBody().path("error").path("code").asText()).isEqualTo("TASK_IN_ACTIVE_FOCUS");

        JsonNode heartbeat = action(auth.getToken(), sessionId, "heartbeat");
        assertThat(heartbeat.path("status").asText()).isEqualTo("running");
        assertThat(pointerCount(auth.getUserId())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tasks WHERE id = ?", Long.class, task.getId())).isEqualTo(1);

        JsonNode terminated = action(auth.getToken(), sessionId, "terminate");
        assertThat(terminated.path("status").asText()).isEqualTo("terminated");
        assertThat(deleteTask(auth.getToken(), task.getId()).getStatusCode().value()).isEqualTo(204);
    }

    @Test
    void otherUserCannotOperateSessionAndAutoPauseKeepsPointer() {
        Auth alice = register();
        Auth bob = register();
        JsonNode started = start(alice.getToken(), Map.of("plannedSeconds", 60));
        String sessionId = started.path("id").asText();

        ResponseEntity<JsonNode> foreign = post(
                "/api/focus-sessions/" + sessionId + "/heartbeat", null, bob.getToken());
        assertThat(foreign.getStatusCode().value()).isEqualTo(404);
        assertThat(foreign.getBody().path("error").path("code").asText())
                .isEqualTo("FOCUS_SESSION_NOT_FOUND");

        backdateHeartbeat(sessionId, 21);
        boolean paused = focusTimeoutService.pauseIfStale(
                sessionId, LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC));
        assertThat(paused).isTrue();
        assertThat(focusStatus(sessionId)).isEqualTo("paused");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT IFNULL(end_reason, 'NULL') FROM focus_sessions WHERE id = ?",
                String.class, sessionId)).isEqualTo("NULL");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT IFNULL(ended_at, 'NULL') FROM focus_sessions WHERE id = ?",
                String.class, sessionId)).isEqualTo("NULL");
        assertThat(pointerCount(alice.getUserId())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM focus_sessions WHERE id = ?", Long.class, sessionId)).isEqualTo(1);
    }

    @Test
    void activeQueryRestoresRunningPausedAndTaskSummary() {
        Auth auth = register();
        TaskFixture task = createTask(auth.getToken(), 30);

        JsonNode started = start(auth.getToken(), Map.of(
                "taskId", task.getId(),
                "plannedSeconds", 600));
        String sessionId = started.path("id").asText();

        JsonNode activeRunning = getJson("/api/focus-sessions/active", auth.getToken());
        assertThat(activeRunning.path("session").path("id").asText()).isEqualTo(sessionId);
        assertThat(activeRunning.path("session").path("status").asText()).isEqualTo("running");
        assertThat(activeRunning.path("session").path("taskCompleted").asBoolean()).isFalse();
        assertThat(activeRunning.path("task").path("id").asText()).isEqualTo(task.getId());
        assertThat(activeRunning.path("task").path("title").asText()).isEqualTo("专注测试任务");
        assertThat(activeRunning.path("task").path("durationMinutes").asInt()).isEqualTo(30);
        assertThat(activeRunning.path("task").path("focusedSeconds").asLong()).isZero();
        assertThat(activeRunning.path("task").path("completed").asBoolean()).isFalse();

        action(auth.getToken(), sessionId, "pause");
        JsonNode activePaused = getJson("/api/focus-sessions/active", auth.getToken());
        assertThat(activePaused.path("session").path("status").asText()).isEqualTo("paused");
        assertThat(activePaused.path("session").path("taskId").asText()).isEqualTo(task.getId());
        assertThat(activePaused.path("task").path("id").asText()).isEqualTo(task.getId());

        action(auth.getToken(), sessionId, "terminate");
        JsonNode empty = getJson("/api/focus-sessions/active", auth.getToken());
        assertThat(empty.path("session").isNull()).isTrue();
        assertThat(empty.path("task").isNull()).isTrue();

        JsonNode free = start(auth.getToken(), Map.of("plannedSeconds", 60));
        JsonNode activeFree = getJson("/api/focus-sessions/active", auth.getToken());
        assertThat(activeFree.path("session").path("id").asText()).isEqualTo(free.path("id").asText());
        assertThat(activeFree.path("session").path("taskId").isNull()).isTrue();
        assertThat(activeFree.path("task").isNull()).isTrue();
    }

    private JsonNode getJson(String path, String token) {
        HttpHeaders headers = headers(token);
        ResponseEntity<JsonNode> response = restTemplate.exchange(
                baseUrl() + path, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        return response.getBody();
    }

    private Auth register() {
        String username = "it_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        ResponseEntity<JsonNode> response = post("/api/auth/register",
                Map.of("username", username, "password", "123456"), null);
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        return new Auth(
                response.getBody().path("accessToken").asText(),
                response.getBody().path("user").path("id").asText());
    }

    private TaskFixture createTask(String token, int durationMinutes) {
        ResponseEntity<JsonNode> response = post("/api/tasks", Map.of(
                "title", "专注测试任务",
                "durationMinutes", durationMinutes,
                "timeType", "afternoon",
                "date", "2026-11-27"), token);
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        return new TaskFixture(response.getBody().path("id").asText());
    }

    private ResponseEntity<JsonNode> deleteTask(String token, String taskId) {
        HttpHeaders headers = headers(token);
        return restTemplate.exchange(baseUrl() + "/api/tasks/" + taskId,
                HttpMethod.DELETE, new HttpEntity<>(headers), JsonNode.class);
    }

    private JsonNode start(String token, Map<String, Object> body) {
        ResponseEntity<JsonNode> response = post("/api/focus-sessions/start", body, token);
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        return response.getBody();
    }

    private JsonNode action(String token, String sessionId, String action) {
        ResponseEntity<JsonNode> response = post(
                "/api/focus-sessions/" + sessionId + "/" + action, null, token);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        return response.getBody();
    }

    private ResponseEntity<JsonNode> post(String path, Map<String, Object> body, String token) {
        HttpHeaders headers = headers(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<?> entity = body == null ? new HttpEntity<>(headers) : new HttpEntity<>(body, headers);
        return restTemplate.exchange(baseUrl() + path, HttpMethod.POST, entity, JsonNode.class);
    }

    private HttpHeaders headers(String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    private void backdateSession(String sessionId, int seconds) {
        jdbcTemplate.update("UPDATE focus_sessions SET last_resume_at = DATE_SUB(UTC_TIMESTAMP(3), INTERVAL "
                + seconds + " SECOND) WHERE id = ?", sessionId);
    }

    private void backdateHeartbeat(String sessionId, int seconds) {
        jdbcTemplate.update("UPDATE focus_sessions SET last_heartbeat_at = DATE_SUB(UTC_TIMESTAMP(3), INTERVAL "
                + seconds + " SECOND) WHERE id = ?", sessionId);
    }

    private int pointerCount(String userId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_active_focus WHERE user_id = ?", Long.class, userId);
        return count == null ? 0 : count.intValue();
    }

    private String focusStatus(String sessionId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM focus_sessions WHERE id = ?", String.class, sessionId);
    }

    private String focusEndReason(String sessionId) {
        return jdbcTemplate.queryForObject(
                "SELECT end_reason FROM focus_sessions WHERE id = ?", String.class, sessionId);
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + port;
    }

    private static class Auth {

        private final String token;

        private final String userId;

        private Auth(String token, String userId) {
            this.token = token;
            this.userId = userId;
        }

        private String getToken() {
            return token;
        }

        private String getUserId() {
            return userId;
        }
    }

    private static class TaskFixture {

        private final String id;

        private TaskFixture(String id) {
            this.id = id;
        }

        private String getId() {
            return id;
        }
    }
}
