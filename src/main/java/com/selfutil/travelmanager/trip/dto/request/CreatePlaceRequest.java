package com.selfutil.travelmanager.trip.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreatePlaceRequest(
        @NotBlank @Size(max = 200) String name,
        @Size(max = 1000) String note,
        @NotBlank @Size(max = 1000) String googleMapsUrl) {
}
