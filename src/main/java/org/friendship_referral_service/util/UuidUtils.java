package org.friendship_referral_service.util;

import java.util.regex.Pattern;

public final class UuidUtils {

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", Pattern.CASE_INSENSITIVE);

    private UuidUtils() {
    }

    public static boolean isValidUuid(String input) {
        return input != null && UUID_PATTERN.matcher(input).matches();
    }
}
