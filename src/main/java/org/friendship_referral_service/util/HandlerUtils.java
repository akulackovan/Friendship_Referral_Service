package org.friendship_referral_service.util;

import org.friendship_referral_service.exception.BadRequestException;

import java.util.UUID;

public class HandlerUtils {

    public static UUID parseRequestId(String rawRequestId) {
        try {
            return UUID.fromString(rawRequestId);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid request id: " + rawRequestId);
        }
    }
}
