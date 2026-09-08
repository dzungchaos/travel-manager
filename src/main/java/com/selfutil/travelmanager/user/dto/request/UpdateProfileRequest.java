package com.selfutil.travelmanager.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body (layer: dto) for {@code PUT /api/v1/users/me} — full replace of the caller's
 * editable profile fields (not a partial patch: the client must resend the current
 * {@code displayName}/{@code avatarUrl} for any field it isn't changing).
 *
 * @param displayName required, max 100 chars — overwrites {@code User.displayName}
 * @param avatarUrl   optional (nullable, no {@code @NotBlank}), max 500 chars — overwrites
 *                     {@code User.avatarUrl}; this app doesn't host image uploads, so this is
 *                     expected to be a URL to an externally-hosted image, or {@code null} to
 *                     clear it
 */
public record UpdateProfileRequest(
        @NotBlank @Size(max = 100) String displayName,
        @Size(max = 500) String avatarUrl) {
}
