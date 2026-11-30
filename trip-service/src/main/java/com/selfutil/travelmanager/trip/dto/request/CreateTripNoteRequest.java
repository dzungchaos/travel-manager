package com.selfutil.travelmanager.trip.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Layer: dto/request. Body of {@code POST /api/v1/trips/{tripId}/notes} (add-note flow,
 * TripNoteForm in web-app / TripNotesScreen in mobile-app). Free-text note attached to a
 * trip — e.g. a Google Photos folder link, or a short remark like "chuyến này vui". No
 * structure enforced beyond a length cap: not parsed, not validated as a URL.
 *
 * @param content the note text; required, max 2000 chars
 */
public record CreateTripNoteRequest(@NotBlank @Size(max = 2000) String content) {
}
