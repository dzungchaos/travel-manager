package com.selfutil.travelmanager.trip.dto.response;

import java.time.Instant;

public record TripMemberResponse(
        Long userId,
        String displayName,
        String avatarUrl,
        Instant joinedAt) {
}
