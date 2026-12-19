package org.friendship_referral_service.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.friendship_referral_service.entity.enums.FriendshipRequestStatus;

import java.time.Instant;
import java.util.UUID;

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
