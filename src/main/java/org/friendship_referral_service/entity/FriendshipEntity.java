package org.friendship_referral_service.entity;

import java.time.Instant;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class FriendshipEntity {

    private UUID id;
    private UUID userId;
    private UUID friendId;
    private Instant createdAt;
}
