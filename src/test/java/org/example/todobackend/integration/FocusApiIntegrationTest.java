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

/**
 * 专注模式全链路测试。
 *
 * <p>默认跳过；需要 Docker 时执行：
 * {@code RUN_INTEGRATION_TESTS=true mvn -B test -Dtest=FocusApiIntegrationTest}。</p>
 *
 * <p>测试数据只写入 Testcontainers 临时 MySQL，不连接共享数据库；测试结束销毁容器。</p>
 */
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
        TaskFixture task = createTask(auth.token(), 30);

        JsonNode started = start(auth.token(), Map.of(
                "taskId", task.id(),
                "plannedSeconds", 600));
        assertThat(started.path("status").asText()).isEqualTo("running");
        assertThat(started.path("accumulatedSeconds").asInt()).isZero();
        String sessionId = started.path("id").asText();

        backdateSession(sessionId, 100);
        JsonNode heartbeat = action(auth.token(), sessionId, "heartbeat");
        assertThat(heartbeat.path("status").asText()).isEqualTo("running");
        assertThat(heartbeat.path("accumulatedSeconds").asInt()).isBetween(100, 180);
        assertThat(heartbeat.path("serverTime").asText()).endsWith("Z");

        long focused = jdbcTemplate.queryForObject(
                "SELECT focused_seconds FROM tasks WHERE id = ?", Long.class, task.id());
        assertThat(focused).isBetween(100L, 180L);
        boolean completed = jdbcTemplate.queryForObject(
                "SELECT completed FROM tasks WHERE id = ?", Boolean.class, task.id());
        assertThat(completed).isFalse();

        backdateSession(sessionId, 5);
        JsonNode paused = action(auth.token(), sessionId, "pause");
        assertThat(paused.path("status").asText()).isEqualTo("paused");
        assertThat(pointerCount(auth.userId())).isEqualTo(1);

        JsonNode resumed = action(auth.token(), sessionId, "resume");
        assertThat(resumed.path("status").asText()).isEqualTo("running");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT IFNULL(pause_started_at, 'NULL') FROM focus_sessions WHERE id = ?",
                String.class, sessionId)).isEqualTo("NULL");

        JsonNode terminated = action(auth.token(), sessionId, "terminate");
        assertThat(terminated.path("status").asText()).isEqualTo("terminated");
        assertThat(terminated.path("endReason").asText()).isEqualTo("user_terminated");
        assertThat(pointerCount(auth.userId())).isZero();
        assertThat(terminated.has("userId")).isFalse();
        assertThat(terminated.has("lastResumeAt")).isFalse();
        assertThat(terminated.has("lastHeartbeatAt")).isFalse();
        assertThat(terminated.has("pauseStartedAt")).isFalse();
    }

    @Test
    void completeUsesToleranceAndTaskCompletionIsIndependent() {
        Auth auth = register();
        TaskFixture task = createTask(auth.token(), 30);
        JsonNode started = start(auth.token(), Map.of(
                "taskId", task.id(),
                "plannedSeconds", 100));
        String sessionId = started.path("id").asText();
        backdateSession(sessionId, 98);

        JsonNode completed = action(auth.token(), sessionId, "complete");
        assertThat(completed.path("status").asText()).isEqualTo("completed");
        assertThat(completed.path("endReason").asText()).isEqualTo("normal");
        assertThat(completed.path("taskCompleted").asBoolean()).isFalse();
        assertThat(pointerCount(auth.userId())).isZero();
        long focused = jdbcTemplate.queryForObject(
                "SELECT focused_seconds FROM tasks WHERE id = ?", Long.class, task.id());
        assertThat(focused).isBetween(98L, 100L);
        boolean taskCompleted = jdbcTemplate.queryForObject(
                "SELECT completed FROM tasks WHERE id = ?", Boolean.class, task.id());
        assertThat(taskCompleted).isFalse();
    }

    @Test
    void startCreatesNewSessionAndTerminatesOldOne() {
        Auth auth = register();
        JsonNode first = start(auth.token(), Map.of("plannedSeconds", 60));
        String oldSessionId = first.path("id").asText();

        JsonNode second = start(auth.token(), Map.of("plannedSeconds", 60));
        String newSessionId = second.path("id").asText();

        assertThat(newSessionId).isNotEqualTo(oldSessionId);
        assertThat(pointerCount(auth.userId())).isEqualTo(1);
        assertThat(focusStatus(oldSessionId)).isEqualTo("terminated");
        assertThat(focusEndReason(oldSessionId)).isEqualTo("new_session");
        assertThat(focusStatus(newSessionId)).isEqualTo("running");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT session_id FROM user_active_focus WHERE user_id = ?", String.class, auth.userId()))
                .isEqualTo(newSessionId);
    }

    @Test
    void taskDeletionTerminatesSessionWithoutUpdatingTask() {
        Auth auth = register();
        TaskFixture task = createTask(auth.token(), 30);
        JsonNode started = start(auth.token(), Map.of(
                "taskId", task.id(),
                "plannedSeconds", 60));
        String sessionId = started.path("id").asText();

        assertThat(deleteTask(auth.token(), task.id()).getStatusCode().value()).isEqualTo(204);
        JsonNode heartbeat = action(auth.token(), sessionId, "heartbeat");

        assertThat(heartbeat.path("status").asText()).isEqualTo("terminated");
        assertThat(heartbeat.path("endReason").asText()).isEqualTo("task_deleted");
        assertThat(heartbeat.path("taskCompleted").asBoolean()).isFalse();
        assertThat(pointerCount(auth.userId())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tasks WHERE id = ?", Long.class, task.id())).isZero();
    }

    @Test
    void otherUserCannotOperateSessionAndAutoPauseKeepsPointer() {
        Auth alice = register();
        Auth bob = register();
        JsonNode started = start(alice.token(), Map.of("plannedSeconds", 60));
        String sessionId = started.path("id").asText();

        ResponseEntity<JsonNode> foreign = post(
                "/api/focus-sessions/" + sessionId + "/heartbeat", null, bob.token());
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
        assertThat(pointerCount(alice.userId())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM focus_sessions WHERE id = ?", Long.class, sessionId)).isEqualTo(1);
    }

    @Test
    void activeQueryRestoresRunningPausedAndTaskSummary() {
        Auth auth = register();
        TaskFixture task = createTask(auth.token(), 30);

        JsonNode started = start(auth.token(), Map.of(
                "taskId", task.id(),
                "plannedSeconds", 600));
        String sessionId = started.path("id").asText();

        JsonNode activeRunning = getJson("/api/focus-sessions/active", auth.token());
        assertThat(activeRunning.path("session").path("id").asText()).isEqualTo(sessionId);
        assertThat(activeRunning.path("session").path("status").asText()).isEqualTo("running");
        assertThat(activeRunning.path("session").path("taskCompleted").asBoolean()).isFalse();
        assertThat(activeRunning.path("task").path("id").asText()).isEqualTo(task.id());
        assertThat(activeRunning.path("task").path("title").asText()).isEqualTo("专注测试任务");
        assertThat(activeRunning.path("task").path("durationMinutes").asInt()).isEqualTo(30);
        assertThat(activeRunning.path("task").path("focusedSeconds").asLong()).isZero();
        assertThat(activeRunning.path("task").path("completed").asBoolean()).isFalse();

        action(auth.token(), sessionId, "pause");
        JsonNode activePaused = getJson("/api/focus-sessions/active", auth.token());
        assertThat(activePaused.path("session").path("status").asText()).isEqualTo("paused");
        assertThat(activePaused.path("session").path("taskId").asText()).isEqualTo(task.id());
        assertThat(activePaused.path("task").path("id").asText()).isEqualTo(task.id());

        action(auth.token(), sessionId, "terminate");
        JsonNode empty = getJson("/api/focus-sessions/active", auth.token());
        assertThat(empty.path("session").isNull()).isTrue();
        assertThat(empty.path("task").isNull()).isTrue();

        JsonNode free = start(auth.token(), Map.of("plannedSeconds", 60));
        JsonNode activeFree = getJson("/api/focus-sessions/active", auth.token());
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

    private record Auth(String token, String userId) {
    }

    private record TaskFixture(String id) {
    }
}
