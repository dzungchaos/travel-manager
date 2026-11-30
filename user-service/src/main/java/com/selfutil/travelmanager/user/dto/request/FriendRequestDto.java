package com.selfutil.travelmanager.user.dto.request;

/**
 * Request body (layer: dto) for {@code POST /api/v1/friends/requests} — identifies the target of
 * a new friend request. No bean-validation annotations: the "at least one required" rule isn't
 * expressible per-field, so {@code FriendService.resolveTarget} checks it manually and throws
 * {@code IllegalArgumentException} (→ {@code 400}) when both are blank, or when
 * {@code displayName} matches more than one user.
 *
 * @param phoneNumber exact phone number of the target user; takes precedence over
 *                     {@code displayName} when both are given (typical client flow: the user
 *                     already resolved a phone number to a display name via
 *                     {@code GET /users/search?phone=} before submitting this)
 * @param displayName exact display name of the target user; only usable when it uniquely
 *                     identifies one account, since display names aren't unique
 */
public record FriendRequestDto(String phoneNumber, String displayName) {
}
