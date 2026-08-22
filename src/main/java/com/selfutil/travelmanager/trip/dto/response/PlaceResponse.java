package com.selfutil.travelmanager.trip.dto.response;

import com.selfutil.travelmanager.trip.entity.enums.PlaceSource;

import java.time.Instant;

public record PlaceResponse(
        Long id,
        Long tripId,
        String name,
        String note,
        String googleMapsUrl,
        PlaceSource createdFrom,
        Instant createdAt) {
}
