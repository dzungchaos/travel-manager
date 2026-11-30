package com.selfutil.travelmanager.user.exception;

/**
 * Thrown for a refresh-token problem: {@code TokenService.resolveUserId} when the token is
 * missing/unknown/expired/already revoked in Redis, or {@code AuthController} when neither the
 * {@code refreshToken} cookie nor the request body carries a token at all. Mapped by
 * {@link GlobalExceptionHandler#handleInvalidToken} to HTTP {@code 401 Unauthorized} — the
 * client should treat this the same as a logged-out session and send the user back to login.
 */
public class InvalidTokenException extends RuntimeException {
    public InvalidTokenException(String message) {
        super(message);
    }
}
