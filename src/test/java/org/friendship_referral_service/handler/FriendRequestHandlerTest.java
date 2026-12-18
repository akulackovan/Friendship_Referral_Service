package org.friendship_referral_service.handler;

import com.fasterxml.jackson.databind.JsonNode;
import org.friendship_referral_service.entity.enums.FriendshipRequestStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FriendRequestHandlerTest extends FriendsApiTestBase {

    @Test
    @DisplayName("Сценарий 4: U2 отправляет заявку U3. Ответ 200, статус pending, в базе одна открытая заявка, дружбы нет")
    void sendRequest_createsPendingRequest() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");

        JsonNode body = expectJson(sendAs(u2.id(), "POST", "/friend-requests",
                Map.of("receiverId", u3.id().toString())), 200);

        assertEquals("pending", body.get("status").asText());
        assertEquals(u2.id().toString(), body.get("senderId").asText());
        assertEquals(u3.id().toString(), body.get("receiverId").asText());
        assertEquals(1, countPendingRequests());
        assertEquals(0, countFriendshipRows());
    }

    @Test
    @DisplayName("ТЗ 3.1: заявка самому себе -> 400")
    void sendRequest_toSelfReturnsBadRequest() throws Exception {
        TestUser u2 = registerUser("user2");

        expectError(sendAs(u2.id(), "POST", "/friend-requests",
                Map.of("receiverId", u2.id().toString())), 400);
        assertEquals(0, countPendingRequests());
    }

    @Test
    @DisplayName("ТЗ 3.1: получатель не существует -> 404")
    void sendRequest_toUnknownUserReturnsNotFound() throws Exception {
        TestUser u2 = registerUser("user2");

        expectError(sendAs(u2.id(), "POST", "/friend-requests",
                Map.of("receiverId", UUID.randomUUID().toString())), 404);
        assertEquals(0, countPendingRequests());
    }

    @Test
    @DisplayName("ТЗ 3.1: пользователи уже друзья -> 409")
    void sendRequest_whenAlreadyFriendsReturnsConflict() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        becomeFriends(u2, u3);

        expectError(sendAs(u2.id(), "POST", "/friend-requests",
                Map.of("receiverId", u3.id().toString())), 409);
        assertEquals(0, countPendingRequests());
    }

    @Test
    @DisplayName("Сценарий 13: повтор открытой заявки возвращает тот же ID, дублей нет")
    void sendRequest_repeatedOpenRequestReturnsSameRequest() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        UUID firstId = sendFriendRequest(u2, u3);

        JsonNode repeated = expectJson(sendAs(u2.id(), "POST", "/friend-requests",
                Map.of("receiverId", u3.id().toString())), 200);

        assertEquals(firstId.toString(), repeated.get("id").asText());
        assertEquals(1, countPendingRequests());
    }

    @Test
    @DisplayName("Сценарий 8: встречная заявка при открытой первой возвращает 409")
    void sendRequest_reverseOpenRequestReturnsConflict() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        sendFriendRequest(u2, u3);

        expectError(sendAs(u3.id(), "POST", "/friend-requests",
                Map.of("receiverId", u2.id().toString())), 409);
        assertEquals(1, countPendingRequests());
    }

    @Test
    @DisplayName("Сценарий 7: после отклонения можно отправить новую заявку")
    void sendRequest_afterRejectedRequestCreatesNewRequest() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        UUID firstId = sendFriendRequest(u2, u3);
        rejectFriendRequest(u3, firstId);

        JsonNode second = expectJson(sendAs(u2.id(), "POST", "/friend-requests",
                Map.of("receiverId", u3.id().toString())), 200);

        assertEquals("pending", second.get("status").asText());
        assertNotEquals(firstId.toString(), second.get("id").asText());
        assertEquals(1, countPendingRequests());
        assertEquals(FriendshipRequestStatus.REJECTED,
                friendRequestDao.findById(firstId).orElseThrow().getStatus());
        assertEquals(2, countRequestsBetween(u2, u3));
    }

    static Stream<Arguments> protectedRequests() {
        UUID requestId = UUID.fromString("00000000-0000-0000-0000-000000000900");
        return Stream.of(
                Arguments.of("GET", "/friend-requests/incoming", null),
                Arguments.of("GET", "/friend-requests/outgoing", null),
                Arguments.of("POST", "/friend-requests", Map.of("receiverId", requestId.toString())),
                Arguments.of("POST", "/friend-requests/" + requestId + "/accept", null),
                Arguments.of("POST", "/friend-requests/" + requestId + "/reject", null),
                Arguments.of("POST", "/friend-requests/" + requestId + "/cancel", null));
    }

    @ParameterizedTest(name = "{0} {1}: без X-User-Id -> 401")
    @MethodSource("protectedRequests")
    @DisplayName("ТЗ 4.3: защищённые операции без X-User-Id -> 401")
    void protectedRequests_requireAuthentication(String method, String path, Object body) throws Exception {
        expectError(send(method, path, null, body), 401);
    }

    @ParameterizedTest(name = "X-User-Id={0}: 401")
    @ValueSource(strings = {"not-a-uuid", "11111111-1111-1111-1111-111111111111"})
    @DisplayName("ТЗ 4.3: нераспознанный X-User-Id -> 401")
    void invalidUserIdHeader_returnsUnauthorized(String userIdHeader) throws Exception {
        expectError(send("GET", "/friend-requests/incoming", userIdHeader, null), 401);
    }

    @Test
    @DisplayName("ТЗ 4.5: некорректные данные запроса -> 400")
    void sendRequest_validatesReceiverId() throws Exception {
        TestUser u2 = registerUser("user2");

        expectError(sendAs(u2.id(), "POST", "/friend-requests", Map.of()), 400);
        expectError(sendAs(u2.id(), "POST", "/friend-requests",
                Map.of("receiverId", "not-a-uuid")), 400);
    }

    @Test
    @DisplayName("Сценарий 5: U3 видит входящую заявку от U2, у U2 входящих нет, после решения заявка исчезает")
    void incoming_returnsOnlyPendingRequestsForReceiver() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        UUID requestId = sendFriendRequest(u2, u3);

        JsonNode u3Incoming = expectJson(sendAs(u3.id(), "GET", "/friend-requests/incoming", null), 200);
        assertEquals(1, u3Incoming.get("requests").size());
        JsonNode request = u3Incoming.get("requests").get(0);
        assertEquals(requestId.toString(), request.get("id").asText());
        assertEquals(u2.id().toString(), request.get("senderId").asText());
        assertEquals("pending", request.get("status").asText());

        JsonNode u2Incoming = expectJson(sendAs(u2.id(), "GET", "/friend-requests/incoming", null), 200);
        assertTrue(u2Incoming.get("requests").isEmpty());

        acceptFriendRequest(u3, requestId);

        JsonNode afterAccept = expectJson(sendAs(u3.id(), "GET", "/friend-requests/incoming", null), 200);
        assertTrue(afterAccept.get("requests").isEmpty());
    }

    @Test
    @DisplayName("Сценарий 6: U3 принимает заявку U2 — статус accepted, дружба двусторонняя")
    void accept_byReceiverMarksAcceptedAndCreatesFriendship() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        UUID requestId = sendFriendRequest(u2, u3);

        JsonNode accepted = acceptFriendRequest(u3, requestId);

        assertEquals("accepted", accepted.get("status").asText());
        assertTrue(friendshipDao.areFriends(u2.id(), u3.id()));
        assertEquals(2, countFriendshipRows());
        assertContainsFriend(getFriends(u2), u3);
        assertContainsFriend(getFriends(u3), u2);
    }

    static Stream<Arguments> actionsByWrongActor() {
        return Stream.of(
                Arguments.of("accept", "sender"),
                Arguments.of("accept", "stranger"),
                Arguments.of("reject", "sender"),
                Arguments.of("reject", "stranger"));
    }

    @ParameterizedTest(name = "{0} пользователем {1} -> 403")
    @MethodSource("actionsByWrongActor")
    @DisplayName("Сценарий 8 и ТЗ 4.3: чужое действие над заявкой запрещено — 403, состояние не меняется")
    void requestAction_byWrongActorReturnsForbidden(String action, String actor) throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        TestUser u4 = registerUser("user4");
        UUID requestId = sendFriendRequest(u2, u3);
        UUID actorId = switch (actor) {
            case "sender" -> u2.id();
            case "receiver" -> u3.id();
            default -> u4.id();
        };

        expectError(sendAs(actorId, "POST", "/friend-requests/" + requestId + "/" + action, null), 403);
        assertEquals(FriendshipRequestStatus.PENDING,
                friendRequestDao.findById(requestId).orElseThrow().getStatus());
        assertEquals(0, countFriendshipRows());
    }

    static Stream<Arguments> repeatedActions() {
        return Stream.of(
                Arguments.of("accept", FriendshipRequestStatus.ACCEPTED, 2),
                Arguments.of("reject", FriendshipRequestStatus.REJECTED, 0));
    }

    @ParameterizedTest(name = "{0}: повторное действие -> 200, статус {1}")
    @MethodSource("repeatedActions")
    @DisplayName("Сценарий 13 и ТЗ 3.4: повторное решение идемпотентно (доп. 12: повторная отмена)")
    void requestAction_repeatedIsIdempotent(String action, FriendshipRequestStatus expectedStatus,
                                            int expectedFriendshipRows) throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        UUID requestId = sendFriendRequest(u2, u3);
        String path = "/friend-requests/" + requestId + "/" + action;
        UUID actorId = u3.id();

        expectJson(sendAs(actorId, "POST", path, null), 200);
        JsonNode repeated = expectJson(sendAs(actorId, "POST", path, null), 200);

        assertEquals(expectedStatus.name().toLowerCase(), repeated.get("status").asText());
        assertEquals(expectedStatus, friendRequestDao.findById(requestId).orElseThrow().getStatus());
        assertEquals(expectedFriendshipRows, countFriendshipRows());
    }

    static Stream<Arguments> actionsOnClosedRequests() {
        return Stream.of(
                Arguments.of("accept", FriendshipRequestStatus.REJECTED),
                Arguments.of("accept", FriendshipRequestStatus.CANCELLED),
                Arguments.of("reject", FriendshipRequestStatus.ACCEPTED),
                Arguments.of("reject", FriendshipRequestStatus.CANCELLED));
    }

    @ParameterizedTest(name = "{0} по заявке в статусе {1} -> 409")
    @MethodSource("actionsOnClosedRequests")
    @DisplayName("Сценарий 8 и ТЗ 3.4: действие над закрытой заявкой -> 409, состояние не меняется")
    void requestAction_onClosedRequestReturnsConflict(String action, FriendshipRequestStatus currentStatus)
            throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        UUID requestId = sendFriendRequest(u2, u3);
        closeRequest(currentStatus, u2, u3, requestId);
        UUID actorId = u3.id();

        expectError(sendAs(actorId, "POST", "/friend-requests/" + requestId + "/" + action, null), 409);

        assertEquals(currentStatus, friendRequestDao.findById(requestId).orElseThrow().getStatus());
        assertEquals(currentStatus == FriendshipRequestStatus.ACCEPTED ? 2 : 0, countFriendshipRows());
    }

    @Test
    @DisplayName("Сценарий 7: U3 отклоняет заявку U2 — статус rejected, дружба не создаётся")
    void reject_byReceiverMarksRejectedWithoutFriendship() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        UUID requestId = sendFriendRequest(u2, u3);

        JsonNode rejected = rejectFriendRequest(u3, requestId);

        assertEquals("rejected", rejected.get("status").asText());
        assertEquals(0, countFriendshipRows());
        assertEquals(FriendshipRequestStatus.REJECTED,
                friendRequestDao.findById(requestId).orElseThrow().getStatus());
        JsonNode incoming = expectJson(sendAs(u3.id(), "GET", "/friend-requests/incoming", null), 200);
        assertTrue(incoming.get("requests").isEmpty());
    }

    @Test
    @DisplayName("ТЗ 4.5: заявка не найдена -> 404")
    void accept_unknownRequestReturnsNotFound() throws Exception {
        TestUser u2 = registerUser("user2");

        expectError(sendAs(u2.id(), "POST",
                "/friend-requests/" + UUID.randomUUID() + "/accept", null), 404);
    }

    @Test
    @DisplayName("ТЗ 4.5: некорректный ID заявки -> 400")
    void accept_invalidRequestIdReturnsBadRequest() throws Exception {
        TestUser u2 = registerUser("user2");

        expectError(sendAs(u2.id(), "POST",
                "/friend-requests/not-a-uuid/accept", null), 400);
    }

    private void closeRequest(FriendshipRequestStatus status, TestUser sender, TestUser receiver,
                              UUID requestId) throws Exception {
        switch (status) {
            case ACCEPTED -> acceptFriendRequest(receiver, requestId);
            case REJECTED -> rejectFriendRequest(receiver, requestId);
            case CANCELLED -> cancelFriendRequest(sender, requestId);
            default -> throw new IllegalArgumentException("Unsupported status: " + status);
        }
    }
}
