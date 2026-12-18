package org.friendship_referral_service.handler;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FriendHandlerGetListTest extends FriendsApiTestBase {

    @Test
    @DisplayName("Сценарий 9. U2 и U3 после принятия заявки видят друг друга в списках друзей")
    void getFriends_returnsFriendsAfterRequestAccepted() throws Exception {
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        becomeFriends(u2, u3);

        JsonNode u2Friends = getFriends(u2);
        assertEquals(1, u2Friends.size());
        assertContainsFriend(u2Friends, u3);

        JsonNode u3Friends = getFriends(u3);
        assertEquals(1, u3Friends.size());
        assertContainsFriend(u3Friends, u2);
    }

    @Test
    void getFriends_returnsOnlyIdAndLoginForEachFriend() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerUser("user2");
        becomeFriends(u1, u2);

        JsonNode friend = getFriends(u1).get(0);
        Set<String> fieldNames = new TreeSet<>();
        Iterator<String> names = friend.fieldNames();
        names.forEachRemaining(fieldNames::add);

        assertEquals(Set.of("id", "login"), fieldNames);
        assertEquals(u2.id().toString(), friend.get("id").asText());
        assertEquals(u2.login(), friend.get("login").asText());
    }

    @Test
    @DisplayName("Повторное получение списка друзей возвращает те же сведения")
    void getFriends_returnsSameListOnRepeatedRequests() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        becomeFriends(u1, u2);
        becomeFriends(u1, u3);

        HttpResponse<String> first = sendAs(u1.id(), "GET", "/friends", null);
        HttpResponse<String> second = sendAs(u1.id(), "GET", "/friends", null);

        assertEquals(200, first.statusCode());
        assertEquals(200, second.statusCode());
        assertEquals(first.body(), second.body());

        JsonNode friends = MAPPER.readTree(first.body());
        assertEquals(2, friends.size());
        assertContainsFriend(friends, u2);
        assertContainsFriend(friends, u3);
    }

    @Test
    void getFriends_returnsOnlyActualFriendships() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser friend = registerUser("friend");
        TestUser pendingSender = registerUser("pending");
        TestUser stranger = registerUser("stranger");
        becomeFriends(u1, friend);
        sendFriendRequest(pendingSender, u1);

        JsonNode friends = getFriends(u1);
        assertEquals(1, friends.size());
        assertContainsFriend(friends, friend);
        assertNotContainsFriend(friends, pendingSender);
        assertNotContainsFriend(friends, stranger);
    }

    @Test
    void getFriends_returnsEmptyListWhenNoFriends() throws Exception {
        TestUser u1 = registerUser("user1");

        JsonNode friends = getFriends(u1);
        assertTrue(friends.isArray());
        assertEquals(0, friends.size());
    }

    @Test
    void getFriends_returnsOnlyOwnFriends() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        TestUser u4 = registerUser("user4");
        becomeFriends(u1, u2);
        becomeFriends(u3, u4);

        JsonNode u1Friends = getFriends(u1);
        assertEquals(1, u1Friends.size());
        assertContainsFriend(u1Friends, u2);
        assertNotContainsFriend(u1Friends, u4);

        JsonNode u3Friends = getFriends(u3);
        assertEquals(1, u3Friends.size());
        assertContainsFriend(u3Friends, u4);
        assertNotContainsFriend(u3Friends, u2);
    }

    @Test
    void getFriends_requiresAuthenticatedUser() throws Exception {
        assertEquals(401, send("GET", "/friends", null, null).statusCode());
        assertEquals(401, send("GET", "/friends", "not-a-uuid", null).statusCode());
        assertEquals(401, send("GET", "/friends", UUID.randomUUID().toString(), null).statusCode());
    }

    @Test
    void getFriends_rejectsUnknownRoutesAndMethods() throws Exception {
        TestUser u1 = registerUser("user1");

        assertEquals(404, sendAs(u1.id(), "GET", "/friends/" + u1.id(), null).statusCode());
        assertEquals(404, sendAs(u1.id(), "POST", "/friends", Map.of()).statusCode());
        assertEquals(404, sendAs(u1.id(), "PUT", "/friends", null).statusCode());
    }
}
