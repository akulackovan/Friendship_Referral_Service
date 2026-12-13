package org.friendship_referral_service.entity;

import java.time.Instant;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserEntity {

    private UUID id;
    private String login;
    private String referralCode;
    private UUID invitedBy;
    private Instant createdAt;
}
