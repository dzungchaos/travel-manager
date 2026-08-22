package com.selfutil.travelmanager.trip.dto.response;

import java.time.Instant;
import java.time.LocalDate;

public record TripResponse(
        Long id,
        String name,
        LocalDate startDate,
        LocalDate endDate,
        String defaultCurrency,
        Long ownerId,
        int memberCount,
        Instant createdAt) {
}
