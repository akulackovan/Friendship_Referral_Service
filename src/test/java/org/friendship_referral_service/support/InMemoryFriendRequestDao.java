package org.friendship_referral_service.support;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.friendship_referral_service.dao.FriendRequestDao;
import org.friendship_referral_service.entity.FriendshipRequestEntity;
import org.friendship_referral_service.entity.enums.FriendshipRequestStatus;

public class InMemoryFriendRequestDao implements FriendRequestDao {

    private final Map<UUID, FriendshipRequestEntity> requestsById = new LinkedHashMap<>();

    @Override
    public synchronized Optional<FriendshipRequestEntity> findById(UUID id) {
        return Optional.ofNullable(requestsById.get(id)).map(InMemoryFriendRequestDao::copy);
    }

    @Override
    public synchronized Optional<FriendshipRequestEntity> findPending(UUID senderId, UUID receiverId) {
        return requestsById.values().stream()
                .filter(request -> request.getStatus() == FriendshipRequestStatus.PENDING)
                .filter(request -> request.getSenderId().equals(senderId)
                        && request.getReceiverId().equals(receiverId))
                .findFirst()
                .map(InMemoryFriendRequestDao::copy);
    }

    @Override
    public synchronized List<FriendshipRequestEntity> findIncoming(UUID userId) {
        return requestsById.values().stream()
                .filter(request -> request.getStatus() == FriendshipRequestStatus.PENDING)
                .filter(request -> request.getReceiverId().equals(userId))
                .sorted(Comparator.comparing(FriendshipRequestEntity::getCreatedAt).reversed())
                .map(InMemoryFriendRequestDao::copy)
                .toList();
    }

    @Override
    public synchronized List<FriendshipRequestEntity> findOutgoing(UUID userId) {
        return requestsById.values().stream()
                .filter(request -> request.getSenderId().equals(userId))
                .sorted(Comparator.comparing(FriendshipRequestEntity::getCreatedAt).reversed())
                .map(InMemoryFriendRequestDao::copy)
                .toList();
    }

    @Override
    public synchronized Optional<FriendshipRequestEntity> tryInsertPending(UUID id, UUID senderId,
                                                                           UUID receiverId, Instant now) {
        boolean pendingBetweenUsersExists = requestsById.values().stream()
                .filter(request -> request.getStatus() == FriendshipRequestStatus.PENDING)
                .anyMatch(request -> (request.getSenderId().equals(senderId)
                        && request.getReceiverId().equals(receiverId))
                        || (request.getSenderId().equals(receiverId)
                        && request.getReceiverId().equals(senderId)));
        if (pendingBetweenUsersExists) {
            return Optional.empty();
        }

        FriendshipRequestEntity request = new FriendshipRequestEntity(
                id, senderId, receiverId, FriendshipRequestStatus.PENDING, now, now);
        requestsById.put(id, request);
        return Optional.of(copy(request));
    }

    @Override
    public synchronized int updateStatusIfPending(UUID id, String status, Instant now) {
        FriendshipRequestEntity request = requestsById.get(id);
        if (request == null || request.getStatus() != FriendshipRequestStatus.PENDING) {
            return 0;
        }
        request.setStatus(FriendshipRequestStatus.valueOf(status.toUpperCase(Locale.ROOT)));
        request.setUpdatedAt(now);
        return 1;
    }

    private static FriendshipRequestEntity copy(FriendshipRequestEntity source) {
        return new FriendshipRequestEntity(
                source.getId(),
                source.getSenderId(),
                source.getReceiverId(),
                source.getStatus(),
                source.getCreatedAt(),
                source.getUpdatedAt());
    }
}
