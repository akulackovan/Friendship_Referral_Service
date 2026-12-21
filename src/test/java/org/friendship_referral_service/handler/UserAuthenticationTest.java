package org.friendship_referral_service.handler;

import org.friendship_referral_service.entity.UserEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UserAuthenticationTest extends FriendsApiTestBase {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "not-a-uuid", "00000000-0000-0000-0000-000000000001"})
    @DisplayName("Список приглашённых недоступен без корректного ID зарегистрированного пользователя")
    void referrals_invalidUserId_returns401(String header) throws Exception {
        expectError(send("GET", "/referrals", header, null), 401);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "00000000-0000-0000-0000-000000abcdef",
            "00000000-0000-0000-0000-000000ABCDEF",
            "00000000-0000-0000-0000-000000AbCdEf"
    })
    @DisplayName("Полный UUID принимается в нижнем, верхнем и смешанном регистре")
    void code_fullUuid_returnsReferralCode(String header) throws Exception {
        insertUserWithKnownId();

        var response = expectJson(send("GET", "/code", header, null), 200);
        assertEquals("DEMO0010", response.get("referralCode").asText());
    }

    @Test
    @DisplayName("Сокращённый UUID существующего пользователя отклоняется")
    void code_shortUuid_returns401() throws Exception {
        insertUserWithKnownId();

        expectError(send("GET", "/code", "0-0-0-0-abcdef", null), 401);
    }

    private void insertUserWithKnownId() {
        userDao.insert(UserEntity.builder()
                .id(UUID.fromString("00000000-0000-0000-0000-000000abcdef"))
                .login("user10")
                .referralCode("DEMO0010")
                .build());
    }

    @Test
    @DisplayName("При двух заголовках X-User-Id заявка не создаётся")
    void createRequest_multipleUserIds_returns401WithoutSaving() throws Exception {
        TestUser first = registerUser("user1");
        TestUser second = registerUser("user2");
        TestUser receiver = registerUser("user3");

        var response = sendWithUserIds("POST", "/friend-requests",
                List.of(first.id().toString(), second.id().toString()),
                Map.of("receiverId", receiver.id().toString()));

        expectError(response, 401);
        assertEquals(0, countPendingRequests());
    }
}
