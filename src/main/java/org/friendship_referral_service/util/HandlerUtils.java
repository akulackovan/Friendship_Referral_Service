package org.friendship_referral_service.util;

import org.friendship_referral_service.exception.BadRequestException;

import java.util.UUID;

import static org.friendship_referral_service.util.UuidUtils.isValidUuid;

public class HandlerUtils {

    public static UUID parseRequestId(String rawRequestId) {
        if (!isValidUuid(rawRequestId)) {
            throw new BadRequestException("Expected a UUID in 8-4-4-4-12 format");
        }
        return UUID.fromString(rawRequestId);
    }
}
