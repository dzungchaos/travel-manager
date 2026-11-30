package com.selfutil.travelmanager.trip.dto.response;

import java.time.Instant;

/**
 * Layer: dto/response. Returned by {@code POST /api/v1/trips/{tripId}/members} and
 * {@code GET /api/v1/trips/{tripId}/members}. {@code displayName}/{@code avatarUrl} are not
 * stored locally — resolved live from user-service (via {@code UserServiceClient}, Redis
 * cached 10 minutes) on every response.
 *
 * @param userId      the member's user id
 * @param displayName the member's display name, from user-service; may be {@code null} if
 *                     the lookup failed to return a value
 * @param avatarUrl   the member's avatar URL, from user-service; may be {@code null} if unset
 * @param joinedAt    when this user was added to the trip
 */
public record TripMemberResponse(
        Long userId,
        String displayName,
        String avatarUrl,
        Instant joinedAt) {
}
