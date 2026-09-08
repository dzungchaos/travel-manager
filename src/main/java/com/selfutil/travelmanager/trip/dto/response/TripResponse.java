package com.selfutil.travelmanager.trip.dto.response;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Layer: dto/response. Returned by {@code POST /api/v1/trips}, {@code GET /api/v1/trips},
 * and {@code GET /api/v1/trips/{tripId}}.
 *
 * @param id              trip id
 * @param name            trip name
 * @param startDate       first day of the trip
 * @param endDate         last day of the trip
 * @param defaultCurrency currency all settlement amounts for this trip are expressed in
 * @param ownerId         user id of the trip's creator
 * @param memberCount     current number of trip members, computed at response time (not stored)
 * @param createdAt       when the trip row was created
 */
public record TripResponse(
        Long id,
        String name,
        LocalDate startDate,
        LocalDate endDate,
        String defaultCurrency,
        Long ownerId,
        int memberCount,
        Instant createdAt) {
}
