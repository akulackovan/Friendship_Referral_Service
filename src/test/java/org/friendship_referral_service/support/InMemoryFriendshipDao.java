package org.friendship_referral_service.support;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.friendship_referral_service.dao.FriendshipDao;

public class InMemoryFriendshipDao implements FriendshipDao {

    private record Pair(UUID userId, UUID friendId) {
    }

    private final Map<Pair, UUID> rows = new LinkedHashMap<>();

    @Override
    public synchronized boolean areFriends(UUID userId, UUID friendId) {
        return rows.keySet().stream().anyMatch(pair ->
                (pair.userId().equals(userId) && pair.friendId().equals(friendId))
                        || (pair.userId().equals(friendId) && pair.friendId().equals(userId)));
    }

    @Override
    public synchronized void insertOneDirection(UUID id, UUID userId, UUID friendId, Instant now) {
        rows.putIfAbsent(new Pair(userId, friendId), id);
    }

    @Override
    public synchronized List<UUID> findFriendIdsByUserId(UUID userId) {
        return rows.keySet().stream()
                .filter(pair -> pair.userId().equals(userId))
                .map(Pair::friendId)
                .toList();
    }

    @Override
    public synchronized void removeFriendshipBetween(UUID userId, UUID friendId) {
        List<Pair> toRemove = rows.keySet().stream()
                .filter(pair -> (pair.userId().equals(userId) && pair.friendId().equals(friendId))
                        || (pair.userId().equals(friendId) && pair.friendId().equals(userId)))
                .toList();
        toRemove.forEach(rows::remove);
    }

    public synchronized int countRows() {
        return rows.size();
    }

    public synchronized void clear() {
        rows.clear();
    }
}
