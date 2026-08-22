package com.selfutil.travelmanager.trip.exception;

/** Wraps failures calling user-service so we never leak its raw stack trace to clients. */
public class ExternalServiceException extends RuntimeException {
    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
