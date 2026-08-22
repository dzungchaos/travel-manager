package com.selfutil.travelmanager.trip.exception;

/**
 * Also thrown when the trip exists but the caller is not a member — we don't
 * distinguish the two cases in the response, to avoid leaking trip existence
 * to non-members.
 */
public class TripNotFoundException extends RuntimeException {
    public TripNotFoundException(String message) {
        super(message);
    }
}
