package com.selfutil.travelmanager.user.exception;

/**
 * Thrown by {@code AuthService.register} when the submitted phone number already belongs to an
 * existing account. Mapped by {@link GlobalExceptionHandler#handleDuplicatePhoneNumber} to HTTP
 * {@code 409 Conflict}.
 */
public class DuplicatePhoneNumberException extends RuntimeException {
    public DuplicatePhoneNumberException(String message) {
        super(message);
    }
}
