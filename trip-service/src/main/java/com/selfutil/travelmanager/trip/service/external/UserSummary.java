package com.selfutil.travelmanager.trip.service.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Layer: dto (external client contract). Mirrors user-service's {@code PublicUserResponse} —
 * deserialized from {@code GET /api/v1/users/{id}} responses by {@code UserServiceClient},
 * and also what's cached (as JSON) in Redis under the {@code user_cache:} prefix. Ignores
 * any fields user-service returns that this service doesn't need.
 *
 * @param id          the user's id
 * @param displayName the user's display name, shown throughout trip-service's responses
 *                     (member lists, expense payer/split names, settlement transactions)
 * @param avatarUrl   the user's avatar URL, or {@code null} if unset
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserSummary(Long id, String displayName, String avatarUrl) {
}
