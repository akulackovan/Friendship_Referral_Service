package org.friendship_referral_service.dto.response;

import org.friendship_referral_service.entity.UserEntity;

import java.util.UUID;

public record FriendInfoDto(
        UUID id,
        String login
) {
    public static FriendInfoDto of(UserEntity userEntity) {
        return new FriendInfoDto(userEntity.getId(), userEntity.getLogin());
    }
}
