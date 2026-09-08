package com.selfutil.travelmanager.user.exception;

/**
 * Thrown when a supplied password (or, for a refresh, a user that no longer exists) doesn't
 * check out: {@code AuthService.login} (unknown phone number or wrong password — deliberately
 * the same message/exception for both, to avoid revealing which phone numbers are registered),
 * {@code AuthService.refresh} (the refresh token's subject user was deleted), and
 * {@code UserService.changePassword} (wrong old password). Mapped by
 * {@link GlobalExceptionHandler#handleInvalidCredentials} to HTTP {@code 401 Unauthorized}.
 */
public class InvalidCredentialsException extends RuntimeException {
    public InvalidCredentialsException(String message) {
        super(message);
    }
}
