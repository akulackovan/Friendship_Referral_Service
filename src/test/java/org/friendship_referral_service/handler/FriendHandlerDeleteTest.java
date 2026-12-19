package org.friendship_referral_service.handler;

import java.net.http.HttpResponse;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

class FriendHandlerDeleteTest extends FriendsApiTestBase {

    @Test
    @DisplayName("Сценарий 12. U6 дважды удаляет U1: оба раза 204, списки друзей пусты, U6 остаётся приглашённым U1")
    void deleteFriend_removesFriendshipForBothAndKeepsReferralLink() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u6 = registerInvitedUser("user6", u1);

        becomeFriends(u1, u6);
        assertEquals(2, friendshipDao.countRows());
        assertEquals(1, getFriends(u1).size());
        assertEquals(1, getFriends(u6).size());

        HttpResponse<String> firstDelete = deleteFriend(u6, u1.id());
        HttpResponse<String> repeatedDelete = deleteFriend(u6, u1.id());
        assertEquals(204, firstDelete.statusCode());
        assertEquals(204, repeatedDelete.statusCode());

        assertTrue(getFriends(u6).isEmpty());
        assertTrue(getFriends(u1).isEmpty());
        assertEquals(0, friendshipDao.countRows());

        JsonNode referrals = expectJson(sendAs(u1.id(), "GET", "/referrals", null), 200);
        assertEquals(1, referrals.get("totalCount").asInt());
        assertEquals(u6.id().toString(), referrals.get("invited").get(0).get("id").asText());
        assertEquals(u6.login(), referrals.get("invited").get(0).get("login").asText());
    }

    @Test
    void deleteFriend_byRequestSenderAlsoRemovesFriendshipForBoth() throws Exception {
        TestUser sender = registerUser("sender");
        TestUser receiver = registerUser("receiver");
        becomeFriends(sender, receiver);

        assertEquals(204, deleteFriend(sender, receiver.id()).statusCode());

        assertTrue(getFriends(sender).isEmpty());
        assertTrue(getFriends(receiver).isEmpty());
        assertEquals(0, friendshipDao.countRows());
    }

    @Test
    void deleteFriend_removesOnlySelectedFriend() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerUser("user2");
        TestUser u3 = registerUser("user3");
        becomeFriends(u1, u2);
        becomeFriends(u1, u3);

        assertEquals(204, deleteFriend(u1, u2.id()).statusCode());

        JsonNode u1Friends = getFriends(u1);
        assertEquals(1, u1Friends.size());
        assertContainsFriend(u1Friends, u3);

        assertTrue(getFriends(u2).isEmpty());

        JsonNode u3Friends = getFriends(u3);
        assertEquals(1, u3Friends.size());
        assertContainsFriend(u3Friends, u1);
    }

    @Test
    void deleteFriend_isIdempotentWhenFriendshipDoesNotExist() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerUser("user2");

        HttpResponse<String> firstDelete = deleteFriend(u1, u2.id());
        HttpResponse<String> repeatedDelete = deleteFriend(u1, u2.id());
        assertEquals(204, firstDelete.statusCode());
        assertEquals(204, repeatedDelete.statusCode());

        assertEquals(204, deleteFriend(u1, UUID.randomUUID()).statusCode());
        assertEquals(204, deleteFriend(u1, u1.id()).statusCode());
        assertTrue(getFriends(u1).isEmpty());
        assertTrue(getFriends(u2).isEmpty());
    }

    @Test
    void deleteFriend_doesNotAffectFriendshipsOfOtherUsers() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerUser("user2");
        TestUser stranger = registerUser("stranger");
        becomeFriends(u1, u2);

        assertEquals(204, deleteFriend(stranger, u2.id()).statusCode());
        assertEquals(204, deleteFriend(stranger, u1.id()).statusCode());

        assertTrue(getFriends(stranger).isEmpty());
        assertContainsFriend(getFriends(u1), u2);
        assertContainsFriend(getFriends(u2), u1);
    }

    @Test
    void repeatedAcceptAfterDeletionDoesNotRestoreFriendship() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerUser("user2");

        UUID requestId = sendFriendRequest(u1, u2);
        acceptFriendRequest(u2, requestId);
        assertEquals(204, deleteFriend(u2, u1.id()).statusCode());

        JsonNode reaccepted = acceptFriendRequest(u2, requestId);
        assertEquals("accepted", reaccepted.get("status").asText());

        assertTrue(getFriends(u1).isEmpty());
        assertTrue(getFriends(u2).isEmpty());
        assertEquals(0, friendshipDao.countRows());
    }

    @Test
    void deleteFriend_requiresAuthenticatedUser() throws Exception {
        TestUser u1 = registerUser("user1");
        TestUser u2 = registerUser("user2");
        becomeFriends(u1, u2);

        assertEquals(401, send("DELETE", "/friends/" + u2.id(), null, null).statusCode());
        assertEquals(401, send("DELETE", "/friends/" + u2.id(), "not-a-uuid", null).statusCode());
        assertEquals(401, send("DELETE", "/friends/" + u2.id(), UUID.randomUUID().toString(), null).statusCode());

        assertEquals(2, friendshipDao.countRows());
    }

    @Test
    void deleteFriend_validatesPathAndFriendId() throws Exception {
        TestUser u1 = registerUser("user1");

        assertEquals(400, sendAs(u1.id(), "DELETE", "/friends/not-a-uuid", null).statusCode());
        assertEquals(404, sendAs(u1.id(), "DELETE", "/friends", null).statusCode());
        assertEquals(404, sendAs(u1.id(), "DELETE", "/friends/", null).statusCode());
        assertEquals(404,
                sendAs(u1.id(), "DELETE", "/friends/" + UUID.randomUUID() + "/extra", null).statusCode());
    }
}
