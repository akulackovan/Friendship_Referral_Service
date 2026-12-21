package org.friendship_referral_service.handler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.friendship_referral_service.App;
import org.friendship_referral_service.config.JdbiTransactionRunner;
import org.friendship_referral_service.dao.FriendRequestDao;
import org.friendship_referral_service.dao.FriendshipDao;
import org.friendship_referral_service.dao.UserDao;
import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.postgres.PostgresPlugin;
import org.jdbi.v3.sqlobject.SqlObjectPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.testcontainers.containers.PostgreSQLContainer;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class FriendsApiTestBase {

    protected static final ObjectMapper MAPPER = new ObjectMapper();

    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("referral_db")
                    .withUsername("postgres")
                    .withPassword("password");

    static {
        POSTGRES.start();
        applySchema();
    }

    protected Jdbi jdbi;
    protected UserDao userDao;
    protected FriendshipDao friendshipDao;
    protected FriendRequestDao friendRequestDao;

    private App app;
    private HttpClient client;
    private String baseUrl;

    @BeforeEach
    void setUp() throws IOException {
        clearDatabase();
        startApplication();
    }

    @AfterEach
    void tearDown() {
        stopApplication();
    }

    protected void restartApplication() throws IOException {
        stopApplication();
        startApplication();
    }

    private void startApplication() throws IOException {
        jdbi = Jdbi.create(POSTGRES.getJdbcUrl() + "&currentSchema=referral_service",
                        POSTGRES.getUsername(), POSTGRES.getPassword())
                .installPlugin(new SqlObjectPlugin())
                .installPlugin(new PostgresPlugin());
        userDao = jdbi.onDemand(UserDao.class);
        friendshipDao = jdbi.onDemand(FriendshipDao.class);
        friendRequestDao = jdbi.onDemand(FriendRequestDao.class);

        app = new App(0, 4, new JdbiTransactionRunner(jdbi),
                userDao, friendRequestDao, friendshipDao);
        app.start();

        baseUrl = "http://127.0.0.1:" + app.getPort();
        client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    private void stopApplication() {
        if (app != null) {
            app.stop();
        }
    }

    private static void applySchema() {
        String sql;
        try (InputStream is = FriendsApiTestBase.class.getClassLoader().getResourceAsStream("db/init.sql")) {
            if (is == null) {
                throw new IllegalStateException("db/init.sql not found");
            }
            sql = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read db/init.sql", e);
        }

        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to apply db/init.sql", e);
        }
    }

    private void clearDatabase() {
        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE referral_service.users, referral_service.friendship, "
                    + "referral_service.friendship_request CASCADE");
        } catch (Exception e) {
            throw new IllegalStateException("Failed to clear database", e);
        }
    }

    protected int countFriendshipRows() {
        return jdbi.withHandle(handle -> handle
                .createQuery("SELECT count(*) FROM friendship")
                .mapTo(Integer.class)
                .one());
    }

    protected long countPendingRequests() {
        return jdbi.withHandle(handle -> handle
                .createQuery("SELECT count(*) FROM friendship_request WHERE status = 'pending'")
                .mapTo(Long.class)
                .one());
    }

    protected long countRequestsBetween(TestUser first, TestUser second) {
        return jdbi.withHandle(handle -> handle
                .createQuery("""
                        SELECT count(*) FROM friendship_request
                        WHERE (sender_id = :first AND receiver_id = :second)
                           OR (sender_id = :second AND receiver_id = :first)
                        """)
                .bind("first", first.id())
                .bind("second", second.id())
                .mapTo(Long.class)
                .one());
    }

    protected <T> List<T> runConcurrently(Callable<T>... actions) {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(actions.length);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> action : actions) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return action.call();
                }));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } catch (Exception e) {
            throw new IllegalStateException("Concurrent actions failed", e);
        } finally {
            executor.shutdownNow();
        }
    }

    protected record TestUser(UUID id, String login, String referralCode) {
    }

    protected HttpResponse<String> send(String method, String path, String rawUserId, Object body)
            throws IOException, InterruptedException {
        return sendWithUserIds(method, path, rawUserId == null ? List.of() : List.of(rawUserId), body);
    }

    protected HttpResponse<String> sendWithUserIds(String method, String path, List<String> userIds, Object body)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path));
        for (String userId : userIds) {
            builder.header("X-User-Id", userId);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(body)));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    protected HttpResponse<String> sendRaw(String method, String path, String rawUserId, String rawBody)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Content-Type", "application/json");
        if (rawUserId != null) {
            builder.header("X-User-Id", rawUserId);
        }
        if (rawBody != null) {
            builder.method(method, HttpRequest.BodyPublishers.ofString(rawBody));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    protected HttpResponse<String> sendAs(UUID userId, String method, String path, Object body)
            throws IOException, InterruptedException {
        return send(method, path, userId.toString(), body);
    }

    protected static JsonNode expectJson(HttpResponse<String> response, int expectedStatus)
            throws IOException {
        assertEquals(expectedStatus, response.statusCode(),
                () -> "Unexpected status, body: " + response.body());
        return MAPPER.readTree(response.body());
    }

    protected static JsonNode expectError(HttpResponse<String> response, int expectedStatus)
            throws IOException {
        JsonNode body = expectJson(response, expectedStatus);
        assertTrue(body.hasNonNull("error"), "Expected 'error' field in body: " + response.body());
        assertFalse(body.get("error").asText().isBlank(), "Expected non-empty 'error' message in body: " + response.body());
        return body;
    }

    protected TestUser registerUser(String login) throws Exception {
        HttpResponse<String> response = send("POST", "/register", null, Map.of("login", login));
        return toTestUser(expectJson(response, 200));
    }

    protected TestUser registerInvitedUser(String login, TestUser inviter) throws Exception {
        HttpResponse<String> response = send("POST", "/join", null,
                Map.of("login", login, "code", inviter.referralCode()));
        JsonNode body = expectJson(response, 200);
        assertEquals(inviter.id().toString(), body.get("invitedBy").asText());
        return toTestUser(body);
    }

    protected UUID sendFriendRequest(TestUser sender, TestUser receiver) throws Exception {
        HttpResponse<String> response = sendAs(sender.id(), "POST", "/friend-requests",
                Map.of("receiverId", receiver.id().toString()));
        JsonNode body = expectJson(response, 200);
        assertEquals("pending", body.get("status").asText());
        return UUID.fromString(body.get("id").asText());
    }

    protected JsonNode acceptFriendRequest(TestUser receiver, UUID requestId) throws Exception {
        HttpResponse<String> response = sendAs(receiver.id(), "POST",
                "/friend-requests/" + requestId + "/accept", null);
        return expectJson(response, 200);
    }

    protected JsonNode rejectFriendRequest(TestUser receiver, UUID requestId) throws Exception {
        HttpResponse<String> response = sendAs(receiver.id(), "POST",
                "/friend-requests/" + requestId + "/reject", null);
        return expectJson(response, 200);
    }

    protected JsonNode cancelFriendRequest(TestUser sender, UUID requestId) throws Exception {
        HttpResponse<String> response = sendAs(sender.id(), "POST",
                "/friend-requests/" + requestId + "/cancel", null);
        return expectJson(response, 200);
    }

    protected void becomeFriends(TestUser sender, TestUser receiver) throws Exception {
        UUID requestId = sendFriendRequest(sender, receiver);
        JsonNode accepted = acceptFriendRequest(receiver, requestId);
        assertEquals("accepted", accepted.get("status").asText());
    }

    protected JsonNode getFriends(TestUser user) throws Exception {
        HttpResponse<String> response = sendAs(user.id(), "GET", "/friends", null);
        return expectJson(response, 200);
    }

    protected HttpResponse<String> deleteFriend(TestUser user, UUID friendId)
            throws IOException, InterruptedException {
        return sendAs(user.id(), "DELETE", "/friends/" + friendId, null);
    }

    protected static void assertContainsFriend(JsonNode friends, TestUser expected) {
        for (JsonNode friend : friends) {
            if (friend.get("id").asText().equals(expected.id().toString())) {
                assertEquals(expected.login(), friend.get("login").asText());
                return;
            }
        }
        fail("Expected friend " + expected.login() + " in " + friends);
    }

    protected static void assertNotContainsFriend(JsonNode friends, TestUser unexpected) {
        for (JsonNode friend : friends) {
            if (friend.get("id").asText().equals(unexpected.id().toString())) {
                fail("Unexpected friend " + unexpected.login() + " in " + friends);
            }
        }
    }

    private static TestUser toTestUser(JsonNode node) {
        return new TestUser(
                UUID.fromString(node.get("id").asText()),
                node.get("login").asText(),
                node.get("referralCode").asText());
    }
}
