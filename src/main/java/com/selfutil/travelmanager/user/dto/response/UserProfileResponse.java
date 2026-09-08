package com.selfutil.travelmanager.user.dto.response;

import java.time.Instant;

/**
 * Response body (layer: dto) for {@code GET}/{@code PUT /api/v1/users/me} — the caller's own
 * full profile, including {@code phoneNumber} (which {@link PublicUserResponse} omits, since
 * that DTO is used for looking up other users).
 *
 * @param id          the caller's user id
 * @param phoneNumber the caller's login phone number
 * @param displayName the caller's display name
 * @param avatarUrl   the caller's avatar URL, or {@code null} if unset
 * @param createdAt   when the account was registered
 */
public record UserProfileResponse(
        Long id,
        String phoneNumber,
        String displayName,
        String avatarUrl,
        Instant createdAt) {
}
