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
class MallApiIntegrationTest {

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
    void overviewRedemptionSnapshotAndIsolationFlow() {
        Auth alice = register();
        Auth bob = register();

        JsonNode emptyOverview = overview(alice.getToken()).getBody();
        assertThat(emptyOverview.path("profile").path("points").asLong()).isZero();
        assertThat(emptyOverview.path("profile").path("todayEarned").asLong()).isZero();
        assertThat(emptyOverview.path("profile").path("weekEarned").asLong()).isZero();
        assertThat(emptyOverview.path("items")).isEmpty();

        String cheapItem = testItemId();
        String premiumItem = testItemId();
        insertItem(cheapItem, "小礼品", "便宜礼品", "🎟️", "peach", 500, null);
        insertItem(premiumItem, "大礼品", "高级礼品", "🎁", "sky", 2000, "限量");

        insertTransaction(alice.getUserId(), 1800L, "focus_reward", null);
        insertTransaction(alice.getUserId(), 10000L, "admin_adjustment", null);

        JsonNode overview = overview(alice.getToken()).getBody();
        assertThat(overview.path("profile").path("points").asLong()).isEqualTo(11800);
        assertThat(overview.path("profile").path("todayEarned").asLong()).isEqualTo(1800);
        assertThat(overview.path("profile").path("weekEarned").asLong()).isEqualTo(1800);
        assertThat(overview.path("items")).hasSize(2);
        assertThat(overview.path("items").get(0).path("id").asText()).isEqualTo(cheapItem);
        assertThat(overview.path("items").get(0).path("points").asInt()).isEqualTo(500);
        assertThat(overview.path("items").get(0).has("tag")).isFalse();
        assertThat(overview.path("items").get(1).path("id").asText()).isEqualTo(premiumItem);
        assertThat(overview.path("items").get(1).path("tag").asText()).isEqualTo("限量");
        assertThat(overview.path("items").get(0).has("createdAt")).isFalse();
        assertThat(overview.path("items").get(0).has("updatedAt")).isFalse();

        ResponseEntity<JsonNode> redeemed = redeem(alice.getToken(), cheapItem);
        assertThat(redeemed.getStatusCode().value()).isEqualTo(201);
        JsonNode result = redeemed.getBody();
        assertThat(result.path("profile").path("points").asLong()).isEqualTo(11300);
        assertThat(result.path("profile").path("todayEarned").asLong()).isEqualTo(1800);
        assertThat(result.path("redemption").path("itemId").asText()).isEqualTo(cheapItem);
        assertThat(result.path("redemption").path("name").asText()).isEqualTo("小礼品");
        assertThat(result.path("redemption").path("emoji").asText()).isEqualTo("🎟️");
        assertThat(result.path("redemption").path("tone").asText()).isEqualTo("peach");
        assertThat(result.path("redemption").path("points").asInt()).isEqualTo(500);
        assertThat(result.path("redemption").path("redeemedAt").asText()).endsWith("Z");
        assertThat(result.path("redemption").has("userId")).isFalse();
        assertThat(result.path("redemption").has("user_id")).isFalse();
        String redemptionId = result.path("redemption").path("id").asText();

        Map<String, Object> transaction = jdbcTemplate.queryForMap(
                "SELECT amount, reason, reference_id FROM point_transactions WHERE reference_id = ?",
                redemptionId);
        assertThat(((Number) transaction.get("amount")).longValue()).isEqualTo(-500L);
        assertThat(transaction.get("reason")).isEqualTo("redeem");
        assertThat(transaction.get("reference_id")).isEqualTo(redemptionId);

        Map<String, Object> snapshot = jdbcTemplate.queryForMap(
                "SELECT item_id, item_name, item_emoji, item_tone, points_spent FROM redeemed_gifts WHERE id = ?",
                redemptionId);
        assertThat(snapshot.get("item_id")).isEqualTo(cheapItem);
        assertThat(snapshot.get("item_name")).isEqualTo("小礼品");
        assertThat(snapshot.get("item_emoji")).isEqualTo("🎟️");
        assertThat(snapshot.get("item_tone")).isEqualTo("peach");
        assertThat(((Number) snapshot.get("points_spent")).intValue()).isEqualTo(500);

        JsonNode redemptions = redemptions(alice.getToken()).getBody();
        assertThat(redemptions).hasSize(1);
        assertThat(redemptions.get(0).path("name").asText()).isEqualTo("小礼品");
        assertThat(redemptions(alice.getToken()).getStatusCode().value()).isEqualTo(200);
        assertThat(redemptions(bob.getToken()).getBody()).isEmpty();
        assertThat(overview(bob.getToken()).getBody().path("items")).hasSize(2);
        assertThat(overview(bob.getToken()).getBody().path("profile").path("points").asLong()).isZero();

        jdbcTemplate.update("UPDATE mall_items SET name = ?, points = ?, tone = ? WHERE id = ?",
                "改名礼品", 3000, "stone", cheapItem);
        JsonNode updatedOverview = overview(alice.getToken()).getBody();
        JsonNode updatedCheapItem = findItem(updatedOverview, cheapItem);
        assertThat(updatedCheapItem.path("name").asText()).isEqualTo("改名礼品");
        assertThat(updatedCheapItem.path("points").asInt()).isEqualTo(3000);
        JsonNode historical = redemptions(alice.getToken()).getBody();
        assertThat(historical.get(0).path("name").asText()).isEqualTo("小礼品");
        assertThat(historical.get(0).path("points").asInt()).isEqualTo(500);
        assertThat(historical.get(0).path("tone").asText()).isEqualTo("peach");

        jdbcTemplate.update("DELETE FROM mall_items WHERE id = ?", cheapItem);
        assertThat(overview(alice.getToken()).getBody().path("items")).hasSize(1);
        assertThat(redemptions(alice.getToken()).getBody().get(0).path("name").asText()).isEqualTo("小礼品");

        String expensiveItem = testItemId();
        insertItem(expensiveItem, "超贵礼品", "买不起", "💎", "stone", 999999, null);
        long transactionsBefore = countTransactions(alice.getUserId());
        ResponseEntity<JsonNode> insufficient = redeem(alice.getToken(), expensiveItem);
        assertThat(insufficient.getStatusCode().value()).isEqualTo(409);
        assertThat(insufficient.getBody().path("error").path("code").asText()).isEqualTo("INSUFFICIENT_POINTS");
        assertThat(insufficient.getBody().path("error").path("message").asText()).isEqualTo("积分不足");
        assertThat(countRedemptions(alice.getUserId())).isEqualTo(1);
        assertThat(countTransactions(alice.getUserId())).isEqualTo(transactionsBefore);

        ResponseEntity<JsonNode> missing = redeem(alice.getToken(), testItemId());
        assertThat(missing.getStatusCode().value()).isEqualTo(404);
        assertThat(missing.getBody().path("error").path("code").asText()).isEqualTo("MALL_ITEM_NOT_FOUND");
        assertThat(missing.getBody().path("error").path("message").asText()).isEqualTo("礼品不存在");
    }

    @Test
    void missingTokenIsRejectedOnAllMallEndpoints() {
        assertThat(get("/api/mall/overview", null).getStatusCode().value()).isEqualTo(401);
        assertThat(get("/api/mall/redemptions", null).getStatusCode().value()).isEqualTo(401);
        assertThat(post("/api/mall/items/x/redemptions", (String) null).getStatusCode().value()).isEqualTo(401);
        assertThat(get("/api/mall/overview", "invalid-token").getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void concurrentRedemptionsNeverOverdraw() throws Exception {
        Auth auth = register();
        insertTransaction(auth.getUserId(), 3000L, "focus_reward", null);
        String itemId = testItemId();
        insertItem(itemId, "并发礼品", "并发兑换", "🎁", "lilac", 2000, null);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = executor.submit(() -> redeemConcurrently(auth.getToken(), itemId, ready, start));
            Future<Integer> second = executor.submit(() -> redeemConcurrently(auth.getToken(), itemId, ready, start));
            ready.await(5, TimeUnit.SECONDS);
            start.countDown();

            List<Integer> statuses = List.of(
                    first.get(15, TimeUnit.SECONDS),
                    second.get(15, TimeUnit.SECONDS));
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
            assertThat(overview(auth.getToken()).getBody().path("profile").path("points").asLong()).isEqualTo(1000);
            assertThat(countRedemptions(auth.getUserId())).isEqualTo(1);
            assertThat(countTransactions(auth.getUserId())).isEqualTo(2);
        } finally {
            executor.shutdownNow();
        }
    }

    private int redeemConcurrently(String token,
                                   String itemId,
                                   CountDownLatch ready,
                                   CountDownLatch start) throws Exception {
        ready.countDown();
        start.await(5, TimeUnit.SECONDS);
        return redeem(token, itemId).getStatusCode().value();
    }

    private Auth register() {
        String username = "it_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        ResponseEntity<JsonNode> response = post("/api/auth/register",
                Map.of("username", username, "password", "123456"));
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        return new Auth(
                response.getBody().path("accessToken").asText(),
                response.getBody().path("user").path("id").asText());
    }

    private ResponseEntity<JsonNode> overview(String token) {
        return get("/api/mall/overview", token);
    }

    private ResponseEntity<JsonNode> redemptions(String token) {
        return get("/api/mall/redemptions", token);
    }

    private ResponseEntity<JsonNode> redeem(String token, String itemId) {
        return post("/api/mall/items/" + itemId + "/redemptions", token);
    }

    private ResponseEntity<JsonNode> post(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return restTemplate.exchange(baseUrl() + path, HttpMethod.POST, new HttpEntity<>(headers), JsonNode.class);
    }

    private ResponseEntity<JsonNode> post(String path, Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange(
                baseUrl() + path, HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
    }

    private ResponseEntity<JsonNode> get(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return restTemplate.exchange(
                baseUrl() + path, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
    }

    private void insertItem(String id,
                            String name,
                            String description,
                            String emoji,
                            String tone,
                            int points,
                            String tag) {
        jdbcTemplate.update("""
                        INSERT INTO mall_items (id, name, description, emoji, tone, points, tag)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """,
                id, name, description, emoji, tone, points, tag);
    }

    private void insertTransaction(String userId, long amount, String reason, String referenceId) {
        jdbcTemplate.update("""
                        INSERT INTO point_transactions (id, user_id, amount, reason, reference_id, note, created_at)
                        VALUES (?, ?, ?, ?, ?, NULL, UTC_TIMESTAMP(3))
                        """,
                UUID.randomUUID().toString(), userId, amount, reason, referenceId);
    }

    private JsonNode findItem(JsonNode overview, String itemId) {
        for (JsonNode item : overview.path("items")) {
            if (itemId.equals(item.path("id").asText())) {
                return item;
            }
        }
        throw new AssertionError("item not found in overview: " + itemId);
    }

    private long countRedemptions(String userId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM redeemed_gifts WHERE user_id = ?", Long.class, userId);
        return count == null ? 0L : count;
    }

    private long countTransactions(String userId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM point_transactions WHERE user_id = ?", Long.class, userId);
        return count == null ? 0L : count;
    }

    private String testItemId() {
        return "it-item-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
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
