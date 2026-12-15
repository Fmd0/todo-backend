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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "RUN_INTEGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class UserApiIntegrationTest {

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
    void registerDefaultsSessionRestoreAndProfileUpdate() {
        String username = uniqueUsername();

        ResponseEntity<JsonNode> register = post("/api/auth/register", Map.of(
                "username", username,
                "password", "123456"), null);
        assertThat(register.getStatusCode().value()).isEqualTo(201);
        JsonNode auth = register.getBody();
        String token = auth.path("accessToken").asText();
        JsonNode user = auth.path("user");
        assertThat(token).isNotBlank();
        assertThat(user.path("username").asText()).isEqualTo(username);
        assertThat(user.path("nickname").asText()).isEqualTo("小章鱼");
        assertThat(user.path("avatarId").asText()).isEqualTo("octopus");
        assertThat(user.path("id").asText()).isNotBlank();
        assertThat(user.has("password")).isFalse();
        assertThat(user.has("passwordHash")).isFalse();
        Integer roleCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id = ur.role_id "
                        + "WHERE ur.user_id = ? AND r.code = 'USER'",
                Integer.class, user.path("id").asText());
        assertThat(roleCount).isEqualTo(1);

        String createdAt = user.path("createdAt").asText();
        String updatedAt = user.path("updatedAt").asText();
        assertThat(createdAt).endsWith("Z");
        assertThat(updatedAt).isEqualTo(createdAt);

        ResponseEntity<JsonNode> me = get("/api/users/me", token);
        assertThat(me.getStatusCode().value()).isEqualTo(200);
        assertThat(me.getBody().path("id").asText()).isEqualTo(user.path("id").asText());

        ResponseEntity<JsonNode> patch = patch("/api/users/me", Map.of(
                "nickname", "新昵称",
                "avatarId", "fox"), token);
        assertThat(patch.getStatusCode().value()).isEqualTo(200);
        JsonNode updated = patch.getBody();
        assertThat(updated.path("nickname").asText()).isEqualTo("新昵称");
        assertThat(updated.path("avatarId").asText()).isEqualTo("fox");
        assertThat(Instant.parse(updated.path("updatedAt").asText()))
                .isAfter(Instant.parse(updatedAt));

        ResponseEntity<JsonNode> login = post("/api/auth/login", Map.of(
                "username", username,
                "password", "123456"), null);
        assertThat(login.getStatusCode().value()).isEqualTo(200);
        String newToken = login.getBody().path("accessToken").asText();
        assertThat(newToken).isNotEqualTo(token);
        assertThat(login.getBody().path("user").path("updatedAt").asText())
                .isEqualTo(updated.path("updatedAt").asText());
        assertThat(get("/api/users/me", token).getStatusCode().value()).isEqualTo(200);
        assertThat(get("/api/users/me", newToken).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void duplicateUsernameIsConflictAndUsernameIsCaseSensitive() {
        String username = uniqueUsername();
        assertThat(post("/api/auth/register", Map.of(
                "username", username, "password", "123456"), null).getStatusCode().value()).isEqualTo(201);
        assertThat(post("/api/auth/register", Map.of(
                "username", username, "password", "123456"), null).getStatusCode().value()).isEqualTo(409);

        String upper = "IT_" + username.substring(3);
        assertThat(post("/api/auth/register", Map.of(
                "username", upper, "password", "123456"), null).getStatusCode().value()).isEqualTo(201);

        assertThat(post("/api/auth/login", Map.of(
                "username", upper, "password", "123456"), null).getStatusCode().value()).isEqualTo(200);
        assertThat(post("/api/auth/login", Map.of(
                "username", username, "password", "654321"), null).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void invalidCredentialsUseIdenticalResponse() {
        ResponseEntity<JsonNode> unknownUser = post("/api/auth/login", Map.of(
                "username", uniqueUsername(), "password", "123456"), null);
        String username = uniqueUsername();
        post("/api/auth/register", Map.of("username", username, "password", "123456"), null);
        ResponseEntity<JsonNode> wrongPassword = post("/api/auth/login", Map.of(
                "username", username, "password", "wrong-password"), null);

        assertThat(unknownUser.getStatusCode().value()).isEqualTo(401);
        assertThat(wrongPassword.getStatusCode().value()).isEqualTo(401);
        assertThat(unknownUser.getBody().path("error").path("code").asText())
                .isEqualTo("INVALID_CREDENTIALS");
        assertThat(wrongPassword.getBody().path("error").path("code").asText())
                .isEqualTo(unknownUser.getBody().path("error").path("code").asText());
        assertThat(wrongPassword.getBody().path("error").path("message").asText())
                .isEqualTo(unknownUser.getBody().path("error").path("message").asText())
                .isEqualTo("用户名或密码错误");
    }

    @Test
    void registrationValidationReturnsFieldErrors() {
        ResponseEntity<JsonNode> shortUsername = post("/api/auth/register", Map.of(
                "username", "a", "password", "123456"), null);
        assertThat(shortUsername.getStatusCode().value()).isEqualTo(422);
        assertThat(shortUsername.getBody().path("error").path("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(shortUsername.getBody().path("error").path("fields").path("username").asText())
                .isEqualTo("用户名至少需要 2 个字符");

        ResponseEntity<JsonNode> shortPassword = post("/api/auth/register", Map.of(
                "username", uniqueUsername(), "password", "12345"), null);
        assertThat(shortPassword.getStatusCode().value()).isEqualTo(422);
        assertThat(shortPassword.getBody().path("error").path("fields").path("password").asText())
                .isEqualTo("密码至少需要 6 位");

        ResponseEntity<JsonNode> spacedUsername = post("/api/auth/register", Map.of(
                "username", "a b", "password", "123456"), null);
        assertThat(spacedUsername.getStatusCode().value()).isEqualTo(422);

        ResponseEntity<JsonNode> blankPassword = post("/api/auth/register", Map.of(
                "username", uniqueUsername(), "password", "      "), null);
        assertThat(blankPassword.getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void registerIgnoresServerControlledFields() {
        String suppliedId = UUID.randomUUID().toString();
        String username = uniqueUsername();

        ResponseEntity<JsonNode> register = post("/api/auth/register", Map.of(
                "username", username,
                "password", "123456",
                "id", suppliedId,
                "nickname", "伪造昵称",
                "avatarId", "moon",
                "createdAt", "2020-01-01T00:00:00.000Z",
                "updatedAt", "2020-01-01T00:00:00.000Z"), null);

        assertThat(register.getStatusCode().value()).isEqualTo(201);
        JsonNode user = register.getBody().path("user");
        assertThat(user.path("id").asText()).isNotEqualTo(suppliedId);
        assertThat(user.path("nickname").asText()).isEqualTo("小章鱼");
        assertThat(user.path("avatarId").asText()).isEqualTo("octopus");
        assertThat(user.path("createdAt").asText()).isNotEqualTo("2020-01-01T00:00:00.000Z");
    }

    @Test
    void patchIgnoresImmutableAndServerControlledFields() {
        String username = uniqueUsername();
        ResponseEntity<JsonNode> register = post("/api/auth/register", Map.of(
                "username", username, "password", "123456"), null);
        String token = register.getBody().path("accessToken").asText();
        String originalId = register.getBody().path("user").path("id").asText();
        String originalCreatedAt = register.getBody().path("user").path("createdAt").asText();

        ResponseEntity<JsonNode> patch = patch("/api/users/me", Map.of(
                "nickname", "只改昵称",
                "username", "hacked",
                "password", "hacked-password",
                "id", UUID.randomUUID().toString(),
                "createdAt", "2020-01-01T00:00:00.000Z",
                "updatedAt", "2020-01-01T00:00:00.000Z"), token);

        assertThat(patch.getStatusCode().value()).isEqualTo(200);
        JsonNode user = patch.getBody();
        assertThat(user.path("nickname").asText()).isEqualTo("只改昵称");
        assertThat(user.path("username").asText()).isEqualTo(username);
        assertThat(user.path("id").asText()).isEqualTo(originalId);
        assertThat(user.path("createdAt").asText()).isEqualTo(originalCreatedAt);

        assertThat(post("/api/auth/login", Map.of(
                "username", username, "password", "123456"), null).getStatusCode().value()).isEqualTo(200);
        assertThat(post("/api/auth/login", Map.of(
                "username", username, "password", "hacked-password"), null).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void patchValidationRejectsEmptyAndInvalidValues() {
        String token = post("/api/auth/register", Map.of(
                "username", uniqueUsername(), "password", "123456"), null)
                .getBody().path("accessToken").asText();

        assertThat(patch("/api/users/me", Map.of(), token).getStatusCode().value()).isEqualTo(422);
        assertThat(patch("/api/users/me", Map.of("avatarId", "dragon"), token)
                .getStatusCode().value()).isEqualTo(422);
        assertThat(patch("/api/users/me", Map.of("nickname", "a".repeat(17)), token)
                .getStatusCode().value()).isEqualTo(422);
        assertThat(patch("/api/users/me", Map.of("nickname", "   "), token)
                .getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void missingAndInvalidTokensAreRejected() {
        assertThat(get("/api/users/me", null).getStatusCode().value()).isEqualTo(401);
        assertThat(get("/api/users/me", "invalid-token").getStatusCode().value()).isEqualTo(401);
        assertThat(get("/api/users/me", "invalid-token").getBody()
                .path("error").path("code").asText()).isEqualTo("UNAUTHORIZED");
        assertThat(patch("/api/users/me", Map.of("nickname", "x"), null)
                .getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void passwordIsStoredAsIrreversibleHash() {
        String username = uniqueUsername();
        post("/api/auth/register", Map.of("username", username, "password", "123456"), null);

        String hash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE username = ?", String.class, username);

        assertThat(hash).isNotEqualTo("123456");
        assertThat(hash).startsWith("$2");
        assertThat(hash).hasSize(60);
    }

    @Test
    void twoUsersCanShareNickname() {
        String firstToken = post("/api/auth/register", Map.of(
                "username", uniqueUsername(), "password", "123456"), null)
                .getBody().path("accessToken").asText();
        String secondToken = post("/api/auth/register", Map.of(
                "username", uniqueUsername(), "password", "123456"), null)
                .getBody().path("accessToken").asText();

        assertThat(patch("/api/users/me", Map.of("nickname", "同名昵称"), firstToken)
                .getStatusCode().value()).isEqualTo(200);
        assertThat(patch("/api/users/me", Map.of("nickname", "同名昵称"), secondToken)
                .getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void concurrentRegistrationAllowsOnlyOneSuccess() throws Exception {
        String username = uniqueUsername();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = executor.submit(() -> registerConcurrently(username, ready, start));
            Future<Integer> second = executor.submit(() -> registerConcurrently(username, ready, start));
            ready.await(5, TimeUnit.SECONDS);
            start.countDown();

            List<Integer> statuses = List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        } finally {
            executor.shutdownNow();
        }
    }

    private int registerConcurrently(String username, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        start.await(5, TimeUnit.SECONDS);
        return post("/api/auth/register", Map.of(
                "username", username, "password", "123456"), null).getStatusCode().value();
    }

    private ResponseEntity<JsonNode> post(String path, Map<String, Object> body, String token) {
        return exchange(HttpMethod.POST, path, body, token);
    }

    private ResponseEntity<JsonNode> patch(String path, Map<String, Object> body, String token) {
        return exchange(HttpMethod.PATCH, path, body, token);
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

    private String uniqueUsername() {
        return "it_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }
}
