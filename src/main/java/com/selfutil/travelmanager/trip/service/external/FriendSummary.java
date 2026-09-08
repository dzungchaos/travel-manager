package com.selfutil.travelmanager.trip.service.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Layer: dto (external client contract). Mirrors the fields needed from user-service's
 * {@code FriendResponse} — deserialized from {@code GET /api/v1/friends} responses by
 * {@code UserServiceClient#isFriend}. Ignores any fields user-service returns that this
 * service doesn't need (e.g. the friendship id, the friend's phone number).
 *
 * @param userId the friend's user id — compared against the target user id to decide friendship
 * @param status friendship status as returned by user-service (e.g. {@code "ACCEPTED"});
 *               not currently inspected here since {@code GET /api/v1/friends} only ever
 *               returns already-accepted friendships
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FriendSummary(Long userId, String status) {
}
