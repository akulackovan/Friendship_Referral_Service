package org.friendship_referral_service.handler;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.friendship_referral_service.App;
import org.friendship_referral_service.config.TransactionRunner;
import org.friendship_referral_service.support.InMemoryFriendRequestDao;
import org.friendship_referral_service.support.InMemoryFriendshipDao;
import org.friendship_referral_service.support.InMemoryUserDao;
import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import org.junit.jupiter.api.BeforeEach;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public abstract class FriendsApiTestBase {

    protected static final ObjectMapper MAPPER = new ObjectMapper();

    protected InMemoryUserDao userDao;
    protected InMemoryFriendshipDao friendshipDao;
    protected InMemoryFriendRequestDao friendRequestDao;

    private App app;
    private HttpClient client;
    private String baseUrl;

    @BeforeEach
    void setUp() throws IOException {
        userDao = new InMemoryUserDao();
        friendshipDao = new InMemoryFriendshipDao();
        friendRequestDao = new InMemoryFriendRequestDao();

        TransactionRunner transactionRunner = new TransactionRunner() {
            @Override
            public <T> T run(Supplier<T> action) {
                return action.get();
            }
        };

        app = new App(0, 4, transactionRunner, userDao, friendRequestDao, friendshipDao);
        app.start();

        baseUrl = "http://127.0.0.1:" + app.getPort();
        client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    @AfterEach
    void tearDown() {
        if (app != null) {
            app.stop();
        }
    }

    protected record TestUser(UUID id, String login, String referralCode) {
    }

    protected HttpResponse<String> send(String method, String path, String rawUserId, Object body)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path));
        if (rawUserId != null) {
            builder.header("X-User-Id", rawUserId);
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
