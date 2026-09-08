package com.selfutil.travelmanager.trip.exception;

/**
 * Layer: exception. Thrown by {@code TripNoteService#deleteNote} when a referenced note id
 * either doesn't exist or belongs to a different trip than the one requested — mapped to
 * {@code 404} by {@code GlobalExceptionHandler}.
 */
public class TripNoteNotFoundException extends RuntimeException {
    public TripNoteNotFoundException(String message) {
        super(message);
    }
}
