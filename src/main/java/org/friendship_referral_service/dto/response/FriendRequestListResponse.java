package org.friendship_referral_service.dto.response;

import org.friendship_referral_service.entity.FriendshipRequestEntity;

import java.util.List;

public record FriendRequestListResponse(List<FriendRequestResponse> requests) {

    public static FriendRequestListResponse of(List<FriendshipRequestEntity> requests) {
        return new FriendRequestListResponse(
                requests.stream().map(FriendRequestResponse::of).toList());
    }
}
