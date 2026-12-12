package org.friendship_referral_service.entity;

import java.time.Instant;
import java.util.UUID;

import org.friendship_referral_service.entity.enums.FriendshipRequestStatus;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class FriendshipRequestEntity {

    private UUID id;
    private UUID senderId;
    private UUID receiverId;
    private FriendshipRequestStatus status;
    private Instant createdAt;
    private Instant updatedAt;
}
