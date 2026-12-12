package org.friendship_referral_service.dto.response;

import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RegisterResponse(
        UUID id,
        String login,
        String referralCode,
        UUID invitedBy
        ) {}
