package com.selfutil.travelmanager.trip.dto.response;

import java.time.Instant;

public record TripNoteResponse(
        Long id,
        Long tripId,
        String content,
        Long createdBy,
        Instant createdAt) {
}
