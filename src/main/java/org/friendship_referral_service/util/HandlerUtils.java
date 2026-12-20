package org.friendship_referral_service.util;

import org.friendship_referral_service.exception.BadRequestException;

import java.util.UUID;
import java.util.regex.Pattern;

public class HandlerUtils {

    private static final Pattern UUID_FORMAT = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", Pattern.CASE_INSENSITIVE);

    public static UUID parseRequestId(String rawRequestId) {
        if (rawRequestId == null || !UUID_FORMAT.matcher(rawRequestId).matches()) {
            throw new BadRequestException("Expected a UUID in 8-4-4-4-12 format");
        }
        return UUID.fromString(rawRequestId);
    }
}
