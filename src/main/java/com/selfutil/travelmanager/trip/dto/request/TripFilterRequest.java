package com.selfutil.travelmanager.trip.dto.request;

import java.time.LocalDate;

/**
 * Layer: dto/request. Internal parameter object {@code TripController} assembles from the
 * {@code GET /api/v1/trips} query parameters ({@code name}, {@code startDate}, {@code endDate})
 * before handing it to {@code TripService#search} — not bound directly from JSON, so it
 * carries no bean-validation annotations (query params are all optional by nature here).
 *
 * @param name      case-insensitive substring filter on trip name; {@code null}/blank means "no name filter"
 * @param startDate together with {@code endDate}, filters to trips whose date range overlaps
 *                  {@code [startDate, endDate]}; {@code null} means "no lower bound"
 * @param endDate   {@code null} means "no upper bound"
 */
public record TripFilterRequest(String name, LocalDate startDate, LocalDate endDate) {
}
