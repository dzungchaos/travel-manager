package com.selfutil.travelmanager.user.exception;

/**
 * Thrown by {@code FriendService.sendRequest} for an invalid friendship state transition: the
 * caller targeting themselves, a request already pending in either direction, or the two users
 * already being friends. Mapped by {@link GlobalExceptionHandler#handleFriendship} to HTTP
 * {@code 409 Conflict} — the request is well-formed but conflicts with existing state, which is
 * the semantic 409 is meant for (as opposed to 400 for malformed input).
 */
public class FriendshipException extends RuntimeException {
    public FriendshipException(String message) {
        super(message);
    }
}
