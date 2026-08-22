package com.selfutil.travelmanager.trip.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Free-text note attached to a trip — e.g. a Google Photos folder link, or a short
 * remark like "chuyến này vui". No structure enforced beyond a length cap.
 */
public record CreateTripNoteRequest(@NotBlank @Size(max = 2000) String content) {
}
