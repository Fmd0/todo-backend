package org.example.todobackend.integration;

import com.fasterxml.jackson.databind.JsonNode;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "RUN_INTEGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class TaskApiIntegrationTest {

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

    @Test
    void createListUpdateDeleteFlow() {
        Auth auth = register();
        String date = "2026-11-25";

        assertThat(getTasks(auth.getToken(), date).getBody()).isEmpty();

        ResponseEntity<JsonNode> created = createTask(auth.getToken(), Map.of(
                "title", "写周报",
                "durationMinutes", 30,
                "timeType", "afternoon",
                "date", date,
                "emoji", "📝",
                "iconTone", "afternoon",
                "notes", "先整理数据"));
        assertThat(created.getStatusCode().value()).isEqualTo(201);
        JsonNode first = created.getBody();
        String firstId = first.path("id").asText();
        assertThat(first.path("title").asText()).isEqualTo("写周报");
        assertThat(first.path("durationMinutes").asInt()).isEqualTo(30);
        assertThat(first.path("timeType").asText()).isEqualTo("afternoon");
        assertThat(first.path("date").asText()).isEqualTo(date);
        assertThat(first.path("emoji").asText()).isEqualTo("📝");
        assertThat(first.path("iconTone").asText()).isEqualTo("afternoon");
        assertThat(first.path("notes").asText()).isEqualTo("先整理数据");
        assertThat(first.path("completed").asBoolean()).isFalse();
        assertThat(first.path("focusedSeconds").asLong()).isZero();
        assertThat(first.has("userId")).isFalse();
        assertThat(first.has("user_id")).isFalse();

        ResponseEntity<JsonNode> minimal = createTask(auth.getToken(), Map.of(
                "title", "最小任务",
                "durationMinutes", 1,
                "timeType", "anytime",
                "date", date));
        assertThat(minimal.getStatusCode().value()).isEqualTo(201);
        String secondId = minimal.getBody().path("id").asText();
        assertThat(minimal.getBody().path("iconTone").asText()).isEqualTo("neutral");
        assertThat(minimal.getBody().has("emoji")).isFalse();
        assertThat(minimal.getBody().has("notes")).isFalse();

        JsonNode list = getTasks(auth.getToken(), date).getBody();
        assertThat(list).hasSize(2);
        assertThat(List.of(
                list.get(0).path("id").asText(),
                list.get(1).path("id").asText()))
                .containsExactlyInAnyOrder(firstId, secondId);

        ResponseEntity<JsonNode> updated = updateTask(auth.getToken(), firstId, Map.of(
                "title", "更新后的任务",
                "durationMinutes", 45,
                "timeType", "evening",
                "date", "2026-11-26"));
        assertThat(updated.getStatusCode().value()).isEqualTo(200);
        JsonNode updatedBody = updated.getBody();
        assertThat(updatedBody.path("title").asText()).isEqualTo("更新后的任务");
        assertThat(updatedBody.path("durationMinutes").asInt()).isEqualTo(45);
        assertThat(updatedBody.path("timeType").asText()).isEqualTo("evening");
        assertThat(updatedBody.path("date").asText()).isEqualTo("2026-11-26");
        assertThat(updatedBody.path("iconTone").asText()).isEqualTo("neutral");
        assertThat(updatedBody.has("emoji")).isFalse();
        assertThat(updatedBody.has("notes")).isFalse();
        assertThat(updatedBody.path("completed").asBoolean()).isFalse();
        assertThat(updatedBody.path("focusedSeconds").asLong()).isZero();
        assertThat(Instant.parse(updatedBody.path("updatedAt").asText()))
                .isAfter(Instant.parse(first.path("updatedAt").asText()));

        assertThat(getTasks(auth.getToken(), date).getBody()).hasSize(1);
        assertThat(getTasks(auth.getToken(), "2026-11-26").getBody()).hasSize(1);

        assertThat(deleteTask(auth.getToken(), firstId).getStatusCode().value()).isEqualTo(204);
        assertThat(getTasks(auth.getToken(), "2026-11-26").getBody()).isEmpty();
        assertThat(deleteTask(auth.getToken(), firstId).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void userIsolationReturns404AndNeverLeaksOwnership() {
        Auth alice = register();
        Auth bob = register();
        String date = "2026-11-27";

        ResponseEntity<JsonNode> created = createTask(alice.getToken(), Map.of(
                "title", "Alice 的任务",
                "durationMinutes", 30,
                "timeType", "morning",
                "date", date));
        String taskId = created.getBody().path("id").asText();

        assertThat(getTasks(bob.getToken(), date).getBody()).isEmpty();
        assertThat(updateTask(bob.getToken(), taskId, Map.of(
                "title", "被篡改",
                "durationMinutes", 30,
                "timeType", "morning",
                "date", date)).getStatusCode().value()).isEqualTo(404);
        assertThat(deleteTask(bob.getToken(), taskId).getStatusCode().value()).isEqualTo(404);

        JsonNode aliceList = getTasks(alice.getToken(), date).getBody();
        assertThat(aliceList).hasSize(1);
        assertThat(aliceList.get(0).path("title").asText()).isEqualTo("Alice 的任务");
        assertThat(aliceList.get(0).has("userId")).isFalse();
        assertThat(aliceList.get(0).has("user_id")).isFalse();

        String storedUserId = jdbcTemplate.queryForObject(
                "SELECT user_id FROM tasks WHERE id = ?", String.class, taskId);
        assertThat(storedUserId).isEqualTo(alice.getUserId());
    }

    @Test
    void focusedFieldsAreReadOnlyForTaskApi() {
        Auth auth = register();
        String date = "2026-11-28";
        String taskId = createTask(auth.getToken(), Map.of(
                "title", "专注任务",
                "durationMinutes", 30,
                "timeType", "evening",
                "date", date)).getBody().path("id").asText();

        jdbcTemplate.update(
                "UPDATE tasks SET completed = 1, focused_seconds = 123 WHERE id = ?", taskId);

        ResponseEntity<JsonNode> updated = updateTask(auth.getToken(), taskId, Map.of(
                "title", "专注任务已编辑",
                "durationMinutes", 20,
                "timeType", "evening",
                "date", date,
                "completed", false,
                "focusedSeconds", 999,
                "userId", "hacked"));
        assertThat(updated.getStatusCode().value()).isEqualTo(200);
        assertThat(updated.getBody().path("completed").asBoolean()).isTrue();
        assertThat(updated.getBody().path("focusedSeconds").asLong()).isEqualTo(123);
        assertThat(updated.getBody().path("title").asText()).isEqualTo("专注任务已编辑");
        assertThat(updated.getBody().path("durationMinutes").asInt()).isEqualTo(20);

        JsonNode listed = getTasks(auth.getToken(), date).getBody().get(0);
        assertThat(listed.path("completed").asBoolean()).isTrue();
        assertThat(listed.path("focusedSeconds").asLong()).isEqualTo(123);
    }

    @Test
    void validationAndAuthenticationRules() {
        Auth auth = register();

        assertThat(getTasks(null, "2026-11-25").getStatusCode().value()).isEqualTo(401);
        assertThat(getTasks("invalid-token", "2026-11-25").getStatusCode().value()).isEqualTo(401);
        assertThat(get("/api/tasks", null).getStatusCode().value()).isEqualTo(401);

        ResponseEntity<JsonNode> missingDate = getTasks(auth.getToken(), null);
        assertThat(missingDate.getStatusCode().value()).isEqualTo(422);
        assertThat(missingDate.getBody().path("error").path("fields").path("date").asText())
                .isEqualTo("请选择任务日期");

        ResponseEntity<JsonNode> invalidDate = getTasks(auth.getToken(), "2026-02-30");
        assertThat(invalidDate.getStatusCode().value()).isEqualTo(422);
        assertThat(invalidDate.getBody().path("error").path("code").asText()).isEqualTo("VALIDATION_ERROR");

        Map<String, Object> invalid = Map.of(
                "title", " ",
                "durationMinutes", 6000,
                "timeType", "night",
                "date", "2026-02-30",
                "emoji", "a".repeat(33),
                "iconTone", "dark",
                "notes", "a".repeat(2001));
        ResponseEntity<JsonNode> invalidCreate = createTask(auth.getToken(), invalid);
        assertThat(invalidCreate.getStatusCode().value()).isEqualTo(422);
        JsonNode fields = invalidCreate.getBody().path("error").path("fields");
        assertThat(fields.path("title").asText()).isEqualTo("任务标题不能为空");
        assertThat(fields.path("durationMinutes").asText()).isEqualTo("专注时长必须在 1 到 5999 分钟之间");
        assertThat(fields.path("timeType").asText()).isEqualTo("任务时间段不合法");
        assertThat(fields.path("date").asText()).isEqualTo("任务日期格式不正确");
        assertThat(fields.path("emoji").asText()).isEqualTo("任务图标最多 32 个字符");
        assertThat(fields.path("iconTone").asText()).isEqualTo("任务图标背景不合法");
        assertThat(fields.path("notes").asText()).isEqualTo("备注最多 2000 个字符");

        Map<String, Object> stringDuration = Map.of(
                "title", "任务",
                "durationMinutes", "30",
                "timeType", "afternoon",
                "date", "2026-11-25");
        ResponseEntity<JsonNode> stringDurationResponse = createTask(auth.getToken(), stringDuration);
        assertThat(stringDurationResponse.getStatusCode().value()).isEqualTo(422);
        assertThat(stringDurationResponse.getBody().path("error").path("fields")
                .path("durationMinutes").asText()).isEqualTo("专注时长必须是整数");

        Map<String, Object> floatDuration = Map.of(
                "title", "任务",
                "durationMinutes", 30.5,
                "timeType", "afternoon",
                "date", "2026-11-25");
        assertThat(createTask(auth.getToken(), floatDuration).getStatusCode().value()).isEqualTo(422);

        Map<String, Object> unknownFields = Map.of(
                "title", "忽略字段任务",
                "durationMinutes", 30,
                "timeType", "afternoon",
                "date", "2026-11-29",
                "userId", "hacked",
                "owner", "hacked",
                "completed", true,
                "focusedSeconds", 999,
                "id", UUID.randomUUID().toString());
        ResponseEntity<JsonNode> unknownResponse = createTask(auth.getToken(), unknownFields);
        assertThat(unknownResponse.getStatusCode().value()).isEqualTo(201);
        assertThat(unknownResponse.getBody().path("completed").asBoolean()).isFalse();
        assertThat(unknownResponse.getBody().path("focusedSeconds").asLong()).isZero();
        assertThat(unknownResponse.getBody().has("userId")).isFalse();
        assertThat(deleteTask(auth.getToken(), unknownResponse.getBody().path("id").asText())
                .getStatusCode().value()).isEqualTo(204);
    }

    @Test
    void sameTitleIsAllowedAndListSortIsStable() {
        Auth auth = register();
        String date = "2026-11-30";
        List<String> ids = new ArrayList<>();
        for (int index = 0; index < 3; index++) {
            ResponseEntity<JsonNode> response = createTask(auth.getToken(), Map.of(
                    "title", "同名任务",
                    "durationMinutes", 30,
                    "timeType", "afternoon",
                    "date", date));
            assertThat(response.getStatusCode().value()).isEqualTo(201);
            ids.add(response.getBody().path("id").asText());
        }

        JsonNode list = getTasks(auth.getToken(), date).getBody();
        assertThat(list).hasSize(3);
        Instant previousCreatedAt = Instant.MIN;
        String previousId = "";
        for (JsonNode task : list) {
            Instant createdAt = Instant.parse(task.path("createdAt").asText());
            String id = task.path("id").asText();
            assertThat(createdAt).isAfterOrEqualTo(previousCreatedAt);
            if (createdAt.equals(previousCreatedAt)) {
                assertThat(id).isGreaterThanOrEqualTo(previousId);
            }
            previousCreatedAt = createdAt;
            previousId = id;
        }
    }

    @Test
    void dateIsStoredAsLiteralCalendarDay() {
        Auth auth = register();
        createTask(auth.getToken(), Map.of(
                "title", "跨年任务",
                "durationMinutes", 30,
                "timeType", "anytime",
                "date", "2026-01-01"));

        assertThat(getTasks(auth.getToken(), "2026-01-01").getBody()).hasSize(1);
        assertThat(getTasks(auth.getToken(), "2025-12-31").getBody()).isEmpty();
    }

    private Auth register() {
        String username = "it_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        ResponseEntity<JsonNode> response = post("/api/auth/register", Map.of(
                "username", username, "password", "123456"), null);
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        return new Auth(
                response.getBody().path("accessToken").asText(),
                response.getBody().path("user").path("id").asText());
    }

    private ResponseEntity<JsonNode> getTasks(String token, String date) {
        return get(date == null ? "/api/tasks" : "/api/tasks?date=" + date, token);
    }

    private ResponseEntity<JsonNode> createTask(String token, Map<String, Object> body) {
        return post("/api/tasks", body, token);
    }

    private ResponseEntity<JsonNode> updateTask(String token, String taskId, Map<String, Object> body) {
        return exchange(HttpMethod.PUT, "/api/tasks/" + taskId, body, token);
    }

    private ResponseEntity<JsonNode> deleteTask(String token, String taskId) {
        return exchange(HttpMethod.DELETE, "/api/tasks/" + taskId, null, token);
    }

    private ResponseEntity<JsonNode> post(String path, Map<String, Object> body, String token) {
        return exchange(HttpMethod.POST, path, body, token);
    }

    private ResponseEntity<JsonNode> get(String path, String token) {
        return exchange(HttpMethod.GET, path, null, token);
    }

    private ResponseEntity<JsonNode> exchange(HttpMethod method,
                                              String path,
                                              Map<String, Object> body,
                                              String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        HttpEntity<?> entity = body == null ? new HttpEntity<>(headers) : new HttpEntity<>(body, headers);
        return restTemplate.exchange(baseUrl() + path, method, entity, JsonNode.class);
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
}
