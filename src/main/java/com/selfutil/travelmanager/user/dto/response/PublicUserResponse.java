package com.selfutil.travelmanager.user.dto.response;

/**
 * Minimal public profile for other services (e.g. trip-service showing member names)
 * or other users to look up — no phone number or other sensitive data.
 */
public record PublicUserResponse(Long id, String displayName, String avatarUrl) {
}
