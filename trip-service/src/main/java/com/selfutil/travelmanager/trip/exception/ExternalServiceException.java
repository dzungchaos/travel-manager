package com.selfutil.travelmanager.trip.exception;

/**
 * Layer: exception. Thrown by {@code UserServiceClient} when a call to user-service fails
 * (network error, timeout, non-2xx response) — wraps the underlying
 * {@link org.springframework.web.client.RestClientException} so callers never leak its raw
 * stack trace to clients. Mapped to {@code 502 Bad Gateway} by {@code GlobalExceptionHandler}.
 */
public class ExternalServiceException extends RuntimeException {
    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
