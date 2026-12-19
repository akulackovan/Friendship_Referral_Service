package org.friendship_referral_service.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.Map;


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
    @DisplayName("Невалидный JSON и пустое тело возвращают 400 Bad Request,  валидный JSON возвращает 200")
    void invalidJson_returns400() throws Exception {
        assertEquals(400, sendRaw("POST", "/register", null, "{\"login\": ").statusCode());
        assertEquals(400, sendRaw("POST", "/register", null, "[1, 2, 3]").statusCode());
        assertEquals(400, sendRaw("POST", "/register", null, "").statusCode());

        HttpResponse<String> validResponse = send("POST", "/register", null, Map.of("login", "valid_user"));
        JsonNode json = expectJson(validResponse, 200);
        assertEquals("valid_user", json.get("login").asText());
    }




}
