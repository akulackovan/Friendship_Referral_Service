package org.friendship_referral_service.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RegisterResponse(
        UUID id,
        String login,
        String referralCode,
        UUID invitedBy
        ) {}
