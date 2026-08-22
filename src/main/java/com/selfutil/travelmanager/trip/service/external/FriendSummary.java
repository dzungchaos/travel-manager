package com.selfutil.travelmanager.trip.service.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Mirrors the fields we need from user-service's FriendResponse. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FriendSummary(Long userId, String status) {
}
