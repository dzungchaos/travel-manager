package com.selfutil.travelmanager.trip.dto.request;

import java.time.LocalDate;

public record TripFilterRequest(String name, LocalDate startDate, LocalDate endDate) {
}
