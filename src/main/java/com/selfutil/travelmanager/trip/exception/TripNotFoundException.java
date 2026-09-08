package com.selfutil.travelmanager.trip.exception;

/**
 * Layer: exception. Thrown by {@code TripAccessGuard#requireMembership} — mapped to
 * {@code 404} by {@code GlobalExceptionHandler}. Thrown both when the trip id simply
 * doesn't exist, and when the trip exists but the caller is not a member; the two cases are
 * deliberately not distinguished in the response, to avoid leaking a trip's existence to
 * users who aren't members of it (docs/API.md: "người ngoài nhận 404, không phải 403").
 */
public class TripNotFoundException extends RuntimeException {
    public TripNotFoundException(String message) {
        super(message);
    }
}
