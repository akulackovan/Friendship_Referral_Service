package org.friendship_referral_service.exception;

public class InvalidReferralCodeException  extends RuntimeException {
    public InvalidReferralCodeException(String message) {
        super(message);
    }
}
