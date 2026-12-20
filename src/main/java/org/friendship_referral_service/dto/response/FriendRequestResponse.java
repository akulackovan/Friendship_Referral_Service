package org.friendship_referral_service.dto.response;

import org.friendship_referral_service.entity.FriendshipRequestEntity;

import java.util.UUID;

public record FriendRequestResponse(
        UUID id,
        UUID senderId,
        UUID receiverId,
        String status
        ) {

    public static FriendRequestResponse of(FriendshipRequestEntity request) {
        return new FriendRequestResponse(
                request.getId(),
                request.getSenderId(),
                request.getReceiverId(),
                request.getStatus().name().toLowerCase());
    }
}
