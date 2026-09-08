package com.selfutil.travelmanager.trip.controller;

import com.selfutil.travelmanager.trip.dto.request.CreateTripRequest;
import com.selfutil.travelmanager.trip.dto.request.TripFilterRequest;
import com.selfutil.travelmanager.trip.dto.response.TripResponse;
import com.selfutil.travelmanager.trip.service.TripService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

import static com.selfutil.travelmanager.trip.util.AuthUtils.currentUserId;

/**
 * Layer: controller ({@code /api/v1/trips}). Trip lifecycle endpoints — all delegate to
 * {@link TripService}. Every endpoint here requires a valid JWT (see
 * {@code SecurityConfig}); the caller's id is read from it via {@code AuthUtils.currentUserId}.
 */
@RestController
@RequestMapping("/api/v1/trips")
public class TripController {

    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    /**
     * {@code POST /api/v1/trips} — creates a trip; the caller automatically becomes its
     * owner and first member. Called from CreateTripPage (web-app) / CreateTripScreen
     * (mobile-app) when the user submits the "new trip" form.
     *
     * @param authentication the caller's authenticated identity (JWT-derived)
     * @param request        {@code {name, startDate, endDate, defaultCurrency}}
     * @return {@code 201} with the created {@link TripResponse}
     */
    @PostMapping
    public ResponseEntity<TripResponse> createTrip(Authentication authentication,
                                                     @Valid @RequestBody CreateTripRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(tripService.createTrip(currentUserId(authentication), request));
    }

    /**
     * {@code GET /api/v1/trips?name=&startDate=&endDate=} — searches/filters the trips the
     * caller is a member of. Called from TripListPage (web-app) / TripListScreen
     * (mobile-app) on load and whenever the search box or date filter changes. All query
     * params are optional.
     *
     * @param authentication the caller's authenticated identity (JWT-derived)
     * @param name           case-insensitive substring filter on trip name
     * @param startDate      lower bound (ISO-8601 date) of the trip date-range overlap filter
     * @param endDate        upper bound (ISO-8601 date) of the trip date-range overlap filter
     * @return {@code 200} with the matching {@link TripResponse} list (possibly empty)
     */
    @GetMapping
    public ResponseEntity<List<TripResponse>> search(
            Authentication authentication,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        var filter = new TripFilterRequest(name, startDate, endDate);
        return ResponseEntity.ok(tripService.search(currentUserId(authentication), filter));
    }

    /**
     * {@code GET /api/v1/trips/{tripId}} — fetches one trip's details. Called when
     * TripDetailPage (web-app) / TripDetailScreen (mobile-app) is opened from the trip list.
     *
     * @param authentication the caller's authenticated identity (JWT-derived)
     * @param tripId         the trip to fetch
     * @return {@code 200} with the {@link TripResponse}, or {@code 404} (via
     *         {@code GlobalExceptionHandler}) if the trip doesn't exist or the caller isn't a member
     */
    @GetMapping("/{tripId}")
    public ResponseEntity<TripResponse> getTrip(Authentication authentication, @PathVariable Long tripId) {
        return ResponseEntity.ok(tripService.getTrip(currentUserId(authentication), tripId));
    }
}
