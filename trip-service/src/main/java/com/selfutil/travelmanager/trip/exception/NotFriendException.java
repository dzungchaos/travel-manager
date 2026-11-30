package com.selfutil.travelmanager.trip.exception;

/**
 * Layer: exception. Thrown by {@code TripMemberService#addMember} when the user being added
 * is not an accepted friend of the caller (per user-service's {@code GET /api/v1/friends}).
 * Mapped to {@code 400} by {@code GlobalExceptionHandler}.
 */
public class NotFriendException extends RuntimeException {
    public NotFriendException(String message) {
        super(message);
    }
}
