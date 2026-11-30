package com.selfutil.travelmanager.trip.dto.response;

import com.selfutil.travelmanager.trip.entity.enums.PlaceSource;

import java.time.Instant;

/**
 * Layer: dto/response. Returned by {@code POST /api/v1/trips/{tripId}/places} and
 * {@code GET /api/v1/trips/{tripId}/places}.
 *
 * @param id            place id
 * @param tripId        the trip this place belongs to
 * @param name          display name of the place
 * @param note          optional free-text note; {@code null} if none was given
 * @param googleMapsUrl the Google Maps URL the client renders as a link
 * @param createdFrom   whether this place was entered manually or created from an expense —
 *                      affects which timestamp the date-range filter uses (see {@link PlaceSource})
 * @param createdAt     when this place row was created (not necessarily the "effective" date
 *                       used for filtering — see {@link PlaceSource#EXPENSE})
 */
public record PlaceResponse(
        Long id,
        Long tripId,
        String name,
        String note,
        String googleMapsUrl,
        PlaceSource createdFrom,
        Instant createdAt) {
}
