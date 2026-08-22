package com.selfutil.travelmanager.trip.service.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Mirrors user-service's PublicUserResponse — ignores fields we don't need. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserSummary(Long id, String displayName, String avatarUrl) {
}
