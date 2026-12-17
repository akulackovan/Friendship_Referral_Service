package org.friendship_referral_service.service;

import lombok.RequiredArgsConstructor;
import org.friendship_referral_service.dao.FriendshipDao;
import org.friendship_referral_service.dao.UserDao;
import org.friendship_referral_service.dto.response.FriendInfoDto;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
public class FriendService {

    private final FriendshipDao friendshipDao;
    private final UserDao userDao;

    public List<FriendInfoDto> getAllFriendsInfo(UUID currentUserId) {
        List<UUID> friendIds = friendshipDao.findFriendIdsByUserId(currentUserId);
        if (friendIds.isEmpty()) {
            return List.of();
        }
        return userDao.findAllByIds(friendIds).stream()
                .map(FriendInfoDto::of)
                .toList();
    }

    public void deleteFriendById(UUID currentUserId, UUID friendId) {
        friendshipDao.removeFriendshipBetween(currentUserId, friendId);
    }
}
