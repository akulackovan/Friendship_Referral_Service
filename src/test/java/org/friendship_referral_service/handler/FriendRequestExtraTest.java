package org.friendship_referral_service.handler;

import com.fasterxml.jackson.databind.JsonNode;
import org.friendship_referral_service.entity.enums.FriendshipRequestStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FriendRequestExtraTest extends FriendsApiTestBase {

    @Test
    @DisplayName("Доп. задание 1: Пользователь получает список отправленных им заявок с корректными получателями и статусами")
    void outgoingRequests_returnsSentRequestsWithCorrectReceiversAndStatuses() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        TestUser u4 = registerUser("user4");
        TestUser u5 = registerUser("user5");

        UUID reqToU3 = sendFriendRequest(u2, u3);
        UUID reqToU4 = sendFriendRequest(u2, u4);
        acceptFriendRequest(u4, reqToU4);
        UUID reqToU5 = sendFriendRequest(u2, u5);
        rejectFriendRequest(u5, reqToU5);

        JsonNode outgoing = expectJson(sendAs(u2.id(), "GET", "/friend-requests/outgoing", null), 200);
        assertEquals(3, outgoing.get("requests").size());
        assertContainsRequest(outgoing, reqToU3, u3, "pending");
        assertContainsRequest(outgoing, reqToU4, u4, "accepted");
        assertContainsRequest(outgoing, reqToU5, u5, "rejected");

        assertTrue(expectJson(sendAs(u3.id(), "GET", "/friend-requests/outgoing", null), 200)
                .get("requests").isEmpty());
        assertTrue(expectJson(sendAs(u4.id(), "GET", "/friend-requests/outgoing", null), 200)
                .get("requests").isEmpty());
        assertTrue(expectJson(sendAs(u5.id(), "GET", "/friend-requests/outgoing", null), 200)
                .get("requests").isEmpty());

        JsonNode u3Incoming = expectJson(sendAs(u3.id(), "GET", "/friend-requests/incoming", null), 200)
                .get("requests");
        assertEquals(1, u3Incoming.size());
        assertEquals(reqToU3.toString(), u3Incoming.get(0).get("id").asText());
        assertEquals(u2.id().toString(), u3Incoming.get(0).get("senderId").asText());
        assertEquals("pending", u3Incoming.get(0).get("status").asText());

        assertTrue(expectJson(sendAs(u4.id(), "GET", "/friend-requests/incoming", null), 200)
                .get("requests").isEmpty());
        assertTrue(expectJson(sendAs(u5.id(), "GET", "/friend-requests/incoming", null), 200)
                .get("requests").isEmpty());
    }

    @Test
    @DisplayName("Доп. задание 2: Отправитель отменяет заявку со статусом pending. Статус меняется на cancelled, после чего новую заявку тому же пользователю можно отправить повторно.")
    void cancelRequest_changesStatusToCancelledAndAllowsNewRequest() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        TestUser u4 = registerUser("user4");

        UUID firstRequestId = sendFriendRequest(u2, u3);

        expectError(sendAs(u3.id(), "POST", "/friend-requests/" + firstRequestId + "/cancel", null), 403);
        expectError(sendAs(u4.id(), "POST", "/friend-requests/" + firstRequestId + "/cancel", null), 403);

        JsonNode cancelled = expectJson(
                sendAs(u2.id(), "POST", "/friend-requests/" + firstRequestId + "/cancel", null), 200);
        assertEquals(firstRequestId.toString(), cancelled.get("id").asText());
        assertEquals("cancelled", cancelled.get("status").asText());
        assertEquals(FriendshipRequestStatus.CANCELLED,
                friendRequestDao.findById(firstRequestId).orElseThrow().getStatus());
        assertEquals(0, countPendingRequests());
        assertEquals(0, countFriendshipRows());

        JsonNode u3Incoming = expectJson(sendAs(u3.id(), "GET", "/friend-requests/incoming", null), 200)
                .get("requests");
        assertTrue(u3Incoming.isEmpty());

        JsonNode cancelledAgain = expectJson(
                sendAs(u2.id(), "POST", "/friend-requests/" + firstRequestId + "/cancel", null), 200);
        assertEquals("cancelled", cancelledAgain.get("status").asText());

        UUID secondRequestId = sendFriendRequest(u2, u3);
        assertNotEquals(firstRequestId, secondRequestId);
        assertEquals(2, countRequestsBetween(u2, u3));
    }

    @ParameterizedTest(name = "заявка в статусе {0}: отмена невозможна")
    @EnumSource(value = FriendshipRequestStatus.class, names = {"ACCEPTED", "REJECTED"})
    @DisplayName("Доп. задание 2: отменить уже обработанную заявку нельзя — 409, состояние не меняется")
    void cancelRequest_onClosedRequestReturnsConflict(FriendshipRequestStatus closedStatus) throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        UUID requestId = sendFriendRequest(u2, u3);
        if (closedStatus == FriendshipRequestStatus.ACCEPTED) {
            acceptFriendRequest(u3, requestId);
        } else {
            rejectFriendRequest(u3, requestId);
        }

        expectError(sendAs(u2.id(), "POST", "/friend-requests/" + requestId + "/cancel", null), 409);
        assertEquals(closedStatus, friendRequestDao.findById(requestId).orElseThrow().getStatus());
        assertEquals(closedStatus == FriendshipRequestStatus.ACCEPTED ? 2 : 0, countFriendshipRows());
    }

    @Test
    @DisplayName("Доп. задание 3: Одновременные запросы — встречные заявки U2 и U3, одна открытая, один получает 409")
    void concurrentOppositeRequests_oneSucceedsWith200AndOtherGets409() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");

        List<HttpResponse<String>> responses = runConcurrently(
                () -> sendAs(u2.id(), "POST", "/friend-requests",
                        Map.of("receiverId", u3.id().toString())),
                () -> sendAs(u3.id(), "POST", "/friend-requests",
                        Map.of("receiverId", u2.id().toString())));

        List<Integer> statuses = responses.stream()
                .map(HttpResponse::statusCode)
                .sorted()
                .toList();
        assertEquals(List.of(200, 409), statuses);
        assertEquals(1, countPendingRequests());
        assertEquals(1, countRequestsBetween(u2, u3));

        JsonNode u2Incoming = expectJson(sendAs(u2.id(), "GET", "/friend-requests/incoming", null), 200)
                .get("requests");
        JsonNode u3Incoming = expectJson(sendAs(u3.id(), "GET", "/friend-requests/incoming", null), 200)
                .get("requests");
        assertEquals(1, u2Incoming.size() + u3Incoming.size());
    }

    @Test
    @DisplayName("Доп. задание 3: Одновременные повторные заявки U2 -> U3 — один ID, дублей нет")
    void concurrentRepeatRequests_returnSameRequest() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");

        List<HttpResponse<String>> responses = runConcurrently(
                () -> sendAs(u2.id(), "POST", "/friend-requests",
                        Map.of("receiverId", u3.id().toString())),
                () -> sendAs(u2.id(), "POST", "/friend-requests",
                        Map.of("receiverId", u3.id().toString())));

        JsonNode firstBody = expectJson(responses.get(0), 200);
        JsonNode secondBody = expectJson(responses.get(1), 200);
        UUID firstId = UUID.fromString(firstBody.get("id").asText());
        UUID secondId = UUID.fromString(secondBody.get("id").asText());

        assertEquals(firstId, secondId);
        assertEquals(1, countPendingRequests());
        assertEquals(1, countRequestsBetween(u2, u3));
    }

    @Test
    @DisplayName("Доп. задание 3: Одновременное принятие одной заявки U2 -> U3 — одна дружба")
    void concurrentAccept_createsSingleFriendship() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        UUID requestId = sendFriendRequest(u2, u3);

        List<HttpResponse<String>> responses = runConcurrently(
                () -> sendAs(u3.id(), "POST",
                        "/friend-requests/" + requestId + "/accept", null),
                () -> sendAs(u3.id(), "POST",
                        "/friend-requests/" + requestId + "/accept", null));

        expectJson(responses.get(0), 200);
        expectJson(responses.get(1), 200);
        assertEquals(2, countFriendshipRows());
        assertContainsFriend(getFriends(u2), u3);
        assertContainsFriend(getFriends(u3), u2);
    }

    private static void assertContainsRequest(JsonNode outgoing, UUID requestId,
                                              TestUser receiver, String status) {
        for (JsonNode request : outgoing.get("requests")) {
            if (request.get("id").asText().equals(requestId.toString())) {
                assertEquals(receiver.id().toString(), request.get("receiverId").asText());
                assertEquals(status, request.get("status").asText());
                return;
            }
        }
        throw new AssertionError("Request " + requestId + " not found in " + outgoing);
    }
}
