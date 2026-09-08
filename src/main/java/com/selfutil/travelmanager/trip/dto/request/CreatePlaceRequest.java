package com.selfutil.travelmanager.trip.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Layer: dto/request. Body of {@code POST /api/v1/trips/{tripId}/places} when creating a
 * place manually, and also reused (nested) as {@code CreateExpenseRequest.newPlace} when a
 * brand-new place is attached while logging an expense — in that second case
 * {@code PlaceService#createFromExpense} sets {@code createdFrom = EXPENSE} instead of
 * {@code MANUAL}.
 *
 * @param name          display name of the place; required, max 200 chars
 * @param note          optional free-text note; max 1000 chars
 * @param googleMapsUrl a Google Maps URL for the client to render as a link; required, max
 *                      1000 chars, not validated as a well-formed URL (trusted low-stakes input)
 */
public record CreatePlaceRequest(
        @NotBlank @Size(max = 200) String name,
        @Size(max = 1000) String note,
        @NotBlank @Size(max = 1000) String googleMapsUrl) {
}
