package org.friendship_referral_service.handler;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class AppTest extends FriendsApiTestBase {

    @Test
    @DisplayName("Рабочие маршруты доступны, несуществующие пути возвращают 404")
    void routing_validPathsSucceedAndUnknownPathsReturn404() throws Exception {
        assertEquals(200, send("GET", "/health", null, null).statusCode());

        TestUser u1 = registerUser("user1");
        assertEquals(200, sendAs(u1.id(), "GET", "/code", null).statusCode());
        assertEquals(200, sendAs(u1.id(), "GET", "/referrals", null).statusCode());
        assertEquals(200, sendAs(u1.id(), "GET", "/friend-requests/incoming", null).statusCode());
        assertEquals(200, sendAs(u1.id(), "GET", "/friend-requests/outgoing", null).statusCode());
        assertEquals(200, sendAs(u1.id(), "GET", "/friends", null).statusCode());

        assertEquals(404, send("GET", "/", null, null).statusCode());
        assertEquals(404, send("GET", "/unknown", null, null).statusCode());
        assertEquals(404, send("GET", "/register/extra", null, null).statusCode());
    }

    @Test
    @DisplayName("Невалидный JSON и пустое тело возвращают 400 Bad Request, валидный JSON возвращает 200")
    void invalidJson_returns400() throws Exception {
        assertEquals(400, sendRaw("POST", "/register", null, "{\"login\": ").statusCode());
        assertEquals(400, sendRaw("POST", "/register", null, "[1, 2, 3]").statusCode());
        assertEquals(400, sendRaw("POST", "/register", null, "").statusCode());

        HttpResponse<String> validResponse = send("POST", "/register", null, Map.of("login", "valid_user"));
        JsonNode json = expectJson(validResponse, 200);
        assertEquals("valid_user", json.get("login").asText());
    }

    @Test
    @DisplayName("Сценарий 13: Повторная отправка открытой заявки возвращает тот же ID. Повторное принятие не создаёт вторую дружбу. После перезапуска коды, заявки и связи сохраняются")
    void restartServer_preservesCodesRequestsAndFriendships() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerInvitedUser("user2", u1);

        // Повторная отправка открытой заявки возвращает тот же ID
        JsonNode firstReq = expectJson(
                sendAs(u1.id(), "POST", "/friend-requests", Map.of("receiverId", u2.id().toString())), 200);
        String requestId = firstReq.get("id").asText();
        assertEquals("pending", firstReq.get("status").asText());

        JsonNode secondReq = expectJson(
                sendAs(u1.id(), "POST", "/friend-requests", Map.of("receiverId", u2.id().toString())), 200);
        assertEquals(requestId, secondReq.get("id").asText());
        assertEquals("pending", secondReq.get("status").asText());

        // Повторное принятие не создаёт вторую дружбу
        JsonNode firstAccept = expectJson(
                sendAs(u2.id(), "POST", "/friend-requests/" + requestId + "/accept", null), 200);
        assertEquals("accepted", firstAccept.get("status").asText());

        JsonNode secondAccept = expectJson(
                sendAs(u2.id(), "POST", "/friend-requests/" + requestId + "/accept", null), 200);
        assertEquals("accepted", secondAccept.get("status").asText());

        assertEquals(1, getFriends(u1).size());
        assertEquals(1, getFriends(u2).size());
        assertEquals(2, countFriendshipRows());

        TestUser u3 = registerUser("user3");
        TestUser u4 = registerUser("user4");
        UUID pendingReqId = sendFriendRequest(u3, u4);

        // Перезапуск
        restartApplication();

        // Коды сохраняются
        JsonNode u1Code = expectJson(sendAs(u1.id(), "GET", "/code", null), 200);
        assertEquals(u1.referralCode(), u1Code.get("referralCode").asText());

        JsonNode u2Code = expectJson(sendAs(u2.id(), "GET", "/code", null), 200);
        assertEquals(u2.referralCode(), u2Code.get("referralCode").asText());

        // Связь сохраняется
        JsonNode u1Referrals = expectJson(sendAs(u1.id(), "GET", "/referrals", null), 200);
        assertEquals(1, u1Referrals.get("totalCount").asInt());
        assertEquals(u2.login(), u1Referrals.get("invited").get(0).get("login").asText());

        JsonNode u2Referrals = expectJson(sendAs(u2.id(), "GET", "/referrals", null), 200);
        assertEquals(0, u2Referrals.get("totalCount").asInt());

        // Заявки сохраняются
        JsonNode incomingList = expectJson(sendAs(u4.id(), "GET", "/friend-requests/incoming", null), 200)
                .get("requests");
        assertEquals(1, incomingList.size());
        assertEquals(pendingReqId.toString(), incomingList.get(0).get("id").asText());
        assertEquals("pending", incomingList.get(0).get("status").asText());

        // Дружба сохранилась
        JsonNode u1Friends = getFriends(u1);
        assertEquals(1, u1Friends.size());
        assertContainsFriend(u1Friends, u2);
    }
}
