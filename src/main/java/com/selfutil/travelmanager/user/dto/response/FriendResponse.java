package com.selfutil.travelmanager.user.dto.response;

import com.selfutil.travelmanager.user.entity.FriendshipStatus;

/**
 * Response body (layer: dto) shared by every endpoint under {@code /api/v1/friends} that returns
 * one friend/friend-request — always describes "the other person", never the caller.
 *
 * @param friendshipId id of the underlying {@code Friendship} row — pass this back to
 *                      accept/reject/unfriend endpoints
 * @param userId       the other user's id (not the caller's) — regardless of whether they were
 *                      the requester or target of the underlying {@code Friendship} row
 * @param displayName  the other user's display name, at the time of this response
 * @param phoneNumber  the other user's phone number — safe to expose here because, unlike
 *                      {@code PublicUserResponse}, both sides already know each other's number
 *                      through the friend-request flow (contrast with {@code PublicUserResponse},
 *                      which deliberately omits it for looking up strangers)
 * @param status       {@code PENDING} for an outstanding request, {@code ACCEPTED} for an
 *                      established friendship
 */
public record FriendResponse(
        Long friendshipId,
        Long userId,
        String displayName,
        String phoneNumber,
        FriendshipStatus status) {
}
