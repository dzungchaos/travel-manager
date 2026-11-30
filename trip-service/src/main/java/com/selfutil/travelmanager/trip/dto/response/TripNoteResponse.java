package com.selfutil.travelmanager.trip.dto.response;

import java.time.Instant;

/**
 * Layer: dto/response. Returned by {@code POST /api/v1/trips/{tripId}/notes} and
 * {@code GET /api/v1/trips/{tripId}/notes}.
 *
 * @param id        note id
 * @param tripId    the trip this note belongs to
 * @param content   the note text
 * @param createdBy user id of whoever wrote the note (display only — carries no special
 *                  edit/delete rights, since any trip member can delete any note)
 * @param createdAt when the note was created
 */
public record TripNoteResponse(
        Long id,
        Long tripId,
        String content,
        Long createdBy,
        Instant createdAt) {
}
