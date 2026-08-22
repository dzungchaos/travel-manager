package com.selfutil.travelmanager.user.dto.response;

import java.time.Instant;

public record UserProfileResponse(
        Long id,
        String phoneNumber,
        String displayName,
        String avatarUrl,
        Instant createdAt) {
}
