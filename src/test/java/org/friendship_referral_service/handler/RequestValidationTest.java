package org.friendship_referral_service.handler;

import org.friendship_referral_service.entity.UserEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestValidationTest extends FriendsApiTestBase {

    @ParameterizedTest
    @ValueSource(strings = {
            "null", "{}", "{\"login\":null}", "{\"login\":12345}", "{\"login\":true}",
            "{\"login\":\"alice\",\"login\":\"bob\"}", "{\"login\":\"alice\"} {}",
            "{\"login\":\"alice\",\"unknown\":1}"
    })
    @DisplayName("Регистрация с некорректным JSON или типом поля не создаёт пользователя")
    void register_invalidBody_returns400(String body) throws Exception {
        expectError(sendRaw("POST", "/register", null, body), 400);
        int users = jdbi.withHandle(h -> h.createQuery("SELECT count(*) FROM users").mapTo(Integer.class).one());
        assertEquals(0, users);
    }

    @ParameterizedTest
    @ValueSource(strings = {"   ", " ab ", "user name", "bad!", "123456789012345678901234567890123456789012345678901"})
    @DisplayName("Пустой, слишком короткий, длинный или недопустимый логин отклоняется")
    void register_invalidLogin_returns400(String login) throws Exception {
        expectError(send("POST", "/register", null, Map.of("login", login)), 400);
    }

    @Test
    @DisplayName("После удаления пробелов по краям допустимы логины длиной 3 и 50 символов")
    void register_validLengthBoundaries() throws Exception {
        assertEquals("a_1", registerUser(" a_1 ").login());
        String login = "a".repeat(50);
        assertEquals(login, registerUser(login).login());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc12345", "SHORT", "TOOLONG12", "TEST-123"})
    @DisplayName("Формат кода проверяется одинаково в JSON и в ссылке")
    void join_invalidCode_returns400(String code) throws Exception {
        var bodyError = expectError(send("POST", "/join", null, Map.of("login", "guest", "code", code)), 400);
        var linkError = expectError(send("POST", "/join?ref=" + code, null, Map.of("login", "guest")), 400);
        assertEquals(bodyError, linkError);
        assertTrue(userDao.findByLogin("guest").isEmpty());
    }

    @Test
    @DisplayName("Число вместо строки с кодом не допускается даже при совпадении с кодом в базе")
    void join_numericCode_requiresString() throws Exception {
        userDao.insert(UserEntity.builder().id(UUID.randomUUID()).login("host").referralCode("12345678").build());
        expectError(send("POST", "/join", null, Map.of("login", "guest", "code", 12345678)), 400);
        assertTrue(userDao.findByLogin("guest").isEmpty());
        expectJson(send("POST", "/join?ref=%312345678", null, Map.of("login", "guest", "code", "12345678")), 200);
    }

    @Test
    @DisplayName("Неоднозначное приглашение не создаёт пользователя или реферальную связь")
    void join_ambiguousReferral_returns400() throws Exception {
        TestUser first = registerUser("first");
        TestUser second = registerUser("second");
        String path = "/join?ref=" + first.referralCode();
        expectError(send("POST", path, null, Map.of("login", "guest", "code", second.referralCode())), 400);
        expectError(send("POST", path + "&ref=" + second.referralCode(), null, Map.of("login", "guest")), 400);
        expectError(send("POST", path + "%26other=1", null, Map.of("login", "guest")), 400);
        assertTrue(userDao.findByLogin("guest").isEmpty());
        assertTrue(userDao.findInvitedBy(first.id()).isEmpty());
        assertTrue(userDao.findInvitedBy(second.id()).isEmpty());
    }

    @Test
    @DisplayName("Вместо UUID получателя нельзя передать его двоичное представление в Base64")
    void createRequest_invalidReceiverId_returns400() throws Exception {
        TestUser sender = registerUser("sender");
        insertFriend();
        expectError(sendAs(sender.id(), "POST", "/friend-requests",
                Map.of("receiverId", "AAAAAAAAAAAAAAAAAAAAAQ==")), 400);
        assertEquals(0, countPendingRequests());
    }

    @Test
    @DisplayName("Сокращённый ID друга не удаляет существующую дружбу")
    void deleteFriend_shortId_returns400() throws Exception {
        TestUser sender = registerUser("sender");
        TestUser friend = insertFriend();
        becomeFriends(sender, friend);
        expectError(sendAs(sender.id(), "DELETE", "/friends/0-0-0-0-1", null), 400);
        assertTrue(friendshipDao.areFriends(sender.id(), friend.id()));
        assertEquals(2, countFriendshipRows());
    }

    private TestUser insertFriend() {
        TestUser friend = new TestUser(new UUID(0, 1), "friend", "DEMO0001");
        userDao.insert(UserEntity.builder().id(friend.id()).login(friend.login())
                .referralCode(friend.referralCode()).build());
        return friend;
    }

    @Test
    @DisplayName("Сокращённый ID заявки даёт 400, полный ID отсутствующей заявки даёт 404")
    void requestAction_distinguishesInvalidAndMissingId() throws Exception {
        TestUser user = registerUser("user1");
        expectError(sendAs(user.id(), "POST", "/friend-requests/0-0-0-0-1/accept", null), 400);
        expectError(sendAs(user.id(), "POST", "/friend-requests/" + new UUID(0, 1) + "/accept", null), 404);
    }
}
