package com.selfutil.travelmanager.trip.exception;

/**
 * Layer: exception. Thrown by {@code PlaceService#requirePlace} when a referenced place id
 * either doesn't exist or belongs to a different trip than the one requested — mapped to
 * {@code 404} by {@code GlobalExceptionHandler}.
 */
public class PlaceNotFoundException extends RuntimeException {
    public PlaceNotFoundException(String message) {
        super(message);
    }
}
