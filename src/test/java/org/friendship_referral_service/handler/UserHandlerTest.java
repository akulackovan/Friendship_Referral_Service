package org.friendship_referral_service.handler;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class UserHandlerTest extends FriendsApiTestBase {

    @Test
    @DisplayName("Сценарий 1: получение реферального кода. U1 получает код. Повторный запрос возвращает тот же код, ответ 200. Без указания пользователя, ответ 401")
    void getReferralCode_returnPermanentCodeAndRequiresAuth() throws Exception {
        TestUser u1 = registerUser("user1");

        JsonNode first = expectJson(sendAs(u1.id(), "GET", "/code", null), 200);
        JsonNode second = expectJson(sendAs(u1.id(), "GET", "/code", null), 200);

        assertEquals(u1.referralCode(), first.get("referralCode").asText());
        assertEquals(8, u1.referralCode().length());
        assertEquals(first.get("referralCode").asText(), second.get("referralCode").asText());

        assertEquals(401, send("GET", "/code", null, null).statusCode());
        assertEquals(401, send("GET", "/code", UUID.randomUUID().toString(), null).statusCode());
    }

    @Test
    @DisplayName("Сценарий 2: Регистрация по реферальной ссылке. Несколько новых пользователей регистрируются по ссылке с кодом U1. Созданы U6, U7 и связи U1 → U6, U1 → U7. У U1 два приглашённых, списки друзей пусты")
    void joinWithReferrals_linksRefLinkInviterAndReturnsInvitedList() throws Exception {
        TestUser u1 = registerUser("user1");
        String refLink = "/join?ref=" + u1.referralCode();

        HttpResponse<String> firstResp = send("POST", refLink, null,
                Map.of("login", "user6"));
        JsonNode u6Body = expectJson(firstResp, 200);
        assertEquals(u1.id().toString(), u6Body.get("invitedBy").asText());
        UUID u6Id = UUID.fromString(u6Body.get("id").asText());

        HttpResponse<String> secondResp = send("POST", refLink, null,
                Map.of("login", "user7"));
        JsonNode u7Body = expectJson(secondResp, 200);
        assertEquals(u1.id().toString(), u7Body.get("invitedBy").asText());
        UUID u7Id = UUID.fromString(u7Body.get("id").asText());

        assertNotEquals(u6Id, u7Id);
        assertNotEquals(u6Body.get("referralCode").asText(), u7Body.get("referralCode").asText());

        JsonNode u1Referrals = expectJson(sendAs(u1.id(), "GET", "/referrals", null), 200);
        assertEquals(2, u1Referrals.get("totalCount").asInt());
        assertEquals(2, u1Referrals.get("invited").size());
        Map<String, String> invitedLogins = new HashMap<>();
        for (JsonNode invited : u1Referrals.get("invited")) {
            invitedLogins.put(invited.get("id").asText(), invited.get("login").asText());
        }
        assertEquals("user6", invitedLogins.get(u6Id.toString()));
        assertEquals("user7", invitedLogins.get(u7Id.toString()));

        assertTrue(getFriends(u1).isEmpty());
        assertTrue(expectJson(sendAs(u6Id, "GET", "/friends", null), 200).isEmpty());
        assertTrue(expectJson(sendAs(u7Id, "GET", "/friends", null), 200).isEmpty());

    }

    @Test
    @DisplayName("Сценарий 2: Регистрация по действительному коду в JSON. Новый пользователь user6 регистрируется по коду U1. Созданы U6 и связь U1 → U6. У U1 один приглашённый, списки друзей пусты")
    void joinWithReferrals_linksInviterAndReturnsInvitedList() throws Exception {
        TestUser u1 = registerUser("user1");

        HttpResponse<String> linkResp = send("POST", "/join", null,
                Map.of("login", "user6", "code", u1.referralCode()));
        JsonNode u6Body = expectJson(linkResp, 200);
        assertEquals(u1.id().toString(), u6Body.get("invitedBy").asText());

        JsonNode u1Referrals = expectJson(sendAs(u1.id(), "GET", "/referrals", null), 200);
        assertEquals(1, u1Referrals.get("totalCount").asInt());
        assertEquals(1, u1Referrals.get("invited").size());
        assertEquals("user6", u1Referrals.get("invited").get(0).get("login").asText());
        UUID u6Id = UUID.fromString(u6Body.get("id").asText());
        assertEquals(u6Id.toString(), u1Referrals.get("invited").get(0).get("id").asText());

        assertTrue(getFriends(u1).isEmpty());
        assertTrue(expectJson(sendAs(u6Id, "GET", "/friends", null), 200).isEmpty());

    }

    @Test
    @DisplayName("Сценарий 3: Регистрация с неизвестным кодом. При указании ZZZZ9999 возвращается 400. Пользователь не создаётся, количество приглашённых не меняется")
    void join_rejectsUnknownCodeWithoutCreatingUser() throws Exception {
        TestUser u1 = registerUser("user1");

        String unknownCode = "ZZZZ9999";

        HttpResponse<String> response = send("POST", "/join?ref=" + unknownCode, null,
                Map.of("login", "user6"));
        assertEquals(400, response.statusCode());
        assertTrue(userDao.findByLogin("user6").isEmpty());

        JsonNode u1Referrals = expectJson(sendAs(u1.id(), "GET", "/referrals", null), 200);
        assertEquals(0, u1Referrals.get("totalCount").asInt());

        response = send("POST", "/join", null,
                Map.of("login", "user6", "code", unknownCode));
        assertEquals(400, response.statusCode());
        assertTrue(userDao.findByLogin("user6").isEmpty());

        u1Referrals = expectJson(sendAs(u1.id(), "GET", "/referrals", null), 200);
        assertEquals(0, u1Referrals.get("totalCount").asInt());

    }

    @Test
    @DisplayName("Сценарий 10: Регистрация без кода. Новый пользователь получает ID и свой код, пригласивший отсутствует. Повторная регистрация с тем же логином возвращает 409")
    void register_createsUserAndRejectsDuplicateLogin() throws Exception {
        HttpResponse<String> first = send("POST", "/register", null, Map.of("login", "user1"));
        JsonNode body = expectJson(first, 200);

        assertNotNull(body.get("id").asText());
        assertEquals("user1", body.get("login").asText());
        String code = body.get("referralCode").asText();
        assertEquals(8, code.length());
        assertTrue(code.matches("^[A-Z0-9]{8}$"));
        assertTrue(body.get("invitedBy") == null || body.get("invitedBy").isNull());

        HttpResponse<String> duplicate = send("POST", "/register", null, Map.of("login", "user1"));
        assertEquals(409, duplicate.statusCode());
    }

    @Test
    @DisplayName("Сценарий 11: Список приглашённых. После регистрации U6 по коду U1 список приглашённых U1 содержит U6 и количество 1. У U2 список пуст и количество 0")
    void referrals_returnsEmptyListWhenNoInvitedUsers() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerUser("user2");

        HttpResponse<String> linkResp = send("POST", "/join?ref=" + u1.referralCode(), null,
                Map.of("login", "user6"));
        JsonNode u6Body = expectJson(linkResp, 200);
        assertEquals(u1.id().toString(), u6Body.get("invitedBy").asText());

        JsonNode u1Referrals = expectJson(sendAs(u1.id(), "GET", "/referrals", null), 200);
        assertEquals(1, u1Referrals.get("totalCount").asInt());
        assertEquals(1, u1Referrals.get("invited").size());
        assertEquals("user6", u1Referrals.get("invited").get(0).get("login").asText());
        UUID u6Id = UUID.fromString(u6Body.get("id").asText());
        assertEquals(u6Id.toString(), u1Referrals.get("invited").get(0).get("id").asText());

        JsonNode u2Referrals = expectJson(sendAs(u2.id(), "GET", "/referrals", null), 200);
        assertEquals(0, u2Referrals.get("totalCount").asInt());
        assertTrue(u2Referrals.get("invited").isEmpty());
    }

}
