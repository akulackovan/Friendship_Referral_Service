package org.friendship_referral_service.exception;

public class EndpointNotFoundException extends RuntimeException{
    public EndpointNotFoundException(String message) {
        super(message);
    }
}
