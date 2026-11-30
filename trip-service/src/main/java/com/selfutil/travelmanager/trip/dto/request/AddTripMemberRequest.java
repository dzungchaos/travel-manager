package com.selfutil.travelmanager.trip.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * Layer: dto/request. Body of {@code POST /api/v1/trips/{tripId}/members} (add-member
 * flow). {@code friendUserId} must be an accepted friend of the caller — validated by
 * {@code TripMemberService} via a call to user-service's {@code GET /api/v1/friends}
 * (forwarding the caller's own JWT), not by this DTO.
 *
 * @param friendUserId user id of the friend to add to the trip; required
 */
public record AddTripMemberRequest(@NotNull Long friendUserId) {
}
