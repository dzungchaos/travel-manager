package com.selfutil.travelmanager.user.exception;

/**
 * Thrown by {@code FriendService} when a referenced {@code friendshipId} either doesn't exist,
 * doesn't belong to the caller, or isn't in the expected state for the operation — e.g.
 * accepting/rejecting a request that isn't a pending request addressed to the caller
 * ({@code acceptRequest}/{@code rejectRequest}), or unfriending a relationship that isn't an
 * accepted friendship involving the caller ({@code unfriend}). Mapped by
 * {@link GlobalExceptionHandler#handleFriendRequestNotFound} to HTTP {@code 404 Not Found}.
 */
public class FriendRequestNotFoundException extends RuntimeException {
    public FriendRequestNotFoundException(String message) {
        super(message);
    }
}
