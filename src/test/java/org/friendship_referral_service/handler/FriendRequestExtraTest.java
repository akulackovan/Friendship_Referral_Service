package org.friendship_referral_service.handler;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

class FriendRequestExtraTest extends FriendsApiTestBase {

    @Test
    @DisplayName("Доп. задание 1: Пользователь получает список отправленных им заявок с корректными получателями и статусами")
    void outgoingRequests_returnsSentRequestsWithCorrectReceiversAndStatuses() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");

        UUID reqToU2 = sendFriendRequest(u1, u2);
        UUID reqToU3 = sendFriendRequest(u1, u3);
        acceptFriendRequest(u3, reqToU3);

        JsonNode outgoing = expectJson(sendAs(u1.id(), "GET", "/friend-requests/outgoing", null), 200)
                .get("requests");
        assertEquals(2, outgoing.size());

        // Проверяем, что в ответе присутствуют оба получателя и их актуальные статусы
        boolean foundU2Pending = false;
        boolean foundU3Accepted = false;
        for (JsonNode req : outgoing) {
            String id = req.get("id").asText();
            String receiverId = req.get("receiverId").asText();
            String status = req.get("status").asText();

            if (id.equals(reqToU2.toString()) && receiverId.equals(u2.id().toString()) && "pending".equals(status)) {
                foundU2Pending = true;
            }
            if (id.equals(reqToU3.toString()) && receiverId.equals(u3.id().toString()) && "accepted".equals(status)) {
                foundU3Accepted = true;
            }
        }
        assertTrue(foundU2Pending, "Ожидалась исходящая заявка для U2 со статусом pending");
        assertTrue(foundU3Accepted, "Ожидалась исходящая заявка для U3 со статусом accepted");

        JsonNode u2Outgoing = expectJson(sendAs(u2.id(), "GET", "/friend-requests/outgoing", null), 200)
                .get("requests");
        assertTrue(u2Outgoing.isEmpty());

        JsonNode u3Outgoing = expectJson(sendAs(u3.id(), "GET", "/friend-requests/outgoing", null), 200)
                .get("requests");
        assertTrue(u3Outgoing.isEmpty());

        JsonNode u2Incoming = expectJson(sendAs(u2.id(), "GET", "/friend-requests/incoming", null), 200)
                .get("requests");
        assertFalse(u2Incoming.isEmpty());
        assertEquals(1, u2Incoming.size());
        assertEquals(reqToU2.toString(), u2Incoming.get(0).get("id").asText());
        assertEquals(u1.id().toString(), u2Incoming.get(0).get("senderId").asText());
        assertEquals("pending", u2Incoming.get(0).get("status").asText());


        JsonNode u3Incoming = expectJson(sendAs(u3.id(), "GET", "/friend-requests/incoming", null), 200)
                .get("requests");
        assertTrue(u3Incoming.isEmpty());

    }

    @Test
    @DisplayName("Доп. задание 2: Отправитель отменяет заявку со статусом pending. Статус меняется на cancelled, после чего новую заявку тому же пользователю можно отправить повторно.")
    void cancelRequest_changesStatusToCancelledAndAllowsNewRequest() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerUser("user2");

        UUID firstRequestId = sendFriendRequest(u1, u2);

        assertEquals(403, sendAs(u2.id(), "POST", "/friend-requests/" + firstRequestId + "/cancel", null).statusCode());

        JsonNode cancelled = expectJson(
                sendAs(u1.id(), "POST", "/friend-requests/" + firstRequestId + "/cancel", null), 200);
        assertEquals(firstRequestId.toString(), cancelled.get("id").asText());
        assertEquals("cancelled", cancelled.get("status").asText());

        JsonNode cancelledAgain = expectJson(
                sendAs(u1.id(), "POST", "/friend-requests/" + firstRequestId + "/cancel", null), 200);
        assertEquals("cancelled", cancelledAgain.get("status").asText());

        JsonNode u2Incoming = expectJson(sendAs(u2.id(), "GET", "/friend-requests/incoming", null), 200)
                .get("requests");
        assertTrue(u2Incoming.isEmpty());

        UUID secondRequestId = sendFriendRequest(u1, u2);
        assertNotEquals(firstRequestId, secondRequestId);
    }

    @Test
    @DisplayName("Доп. задание 3: Одновременные запросы")
        void concurrentOppositeRequests_oneSucceedsWith200AndOtherGets409() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch startGate = new CountDownLatch(1);

        try {
            Callable<HttpResponse<String>> u2ToU3 = () -> {
                startGate.await();
                return sendAs(u2.id(), "POST", "/friend-requests", Map.of("receiverId", u3.id().toString()));
            };
            Callable<HttpResponse<String>> u3ToU2 = () -> {
                startGate.await();
                return sendAs(u3.id(), "POST", "/friend-requests", Map.of("receiverId", u2.id().toString()));
            };

            Future<HttpResponse<String>> future1 = pool.submit(u2ToU3);
            Future<HttpResponse<String>> future2 = pool.submit(u3ToU2);

            // U2 и U3 одновременно отправляют друг другу заявки
            startGate.countDown();

            HttpResponse<String> resp1 = future1.get(5, TimeUnit.SECONDS);
            HttpResponse<String> resp2 = future2.get(5, TimeUnit.SECONDS);

            // В результате должна существовать только одна открытая заявка между этими пользователями: один запрос создаёт её, а другой получает ответ 409.
            Set<Integer> statuses = Set.of(resp1.statusCode(), resp2.statusCode());
            assertEquals(Set.of(200, 409), statuses,
                    () -> "Ожидались статусы 200 и 409, получены: " + resp1.statusCode() + " и " + resp2.statusCode());

            JsonNode u2Incoming = expectJson(sendAs(u2.id(), "GET", "/friend-requests/incoming", null), 200).get("requests");
            JsonNode u3Incoming = expectJson(sendAs(u3.id(), "GET", "/friend-requests/incoming", null), 200).get("requests");
            assertEquals(1, u2Incoming.size() + u3Incoming.size());
        } finally {
            pool.shutdownNow();
        }
    }


}
