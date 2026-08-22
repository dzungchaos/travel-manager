package com.selfutil.travelmanager.trip.dto.request;

import jakarta.validation.constraints.NotNull;

public record AddTripMemberRequest(@NotNull Long friendUserId) {
}
