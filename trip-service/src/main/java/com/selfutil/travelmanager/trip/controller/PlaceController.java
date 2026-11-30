package com.selfutil.travelmanager.trip.controller;

import com.selfutil.travelmanager.trip.dto.request.CreatePlaceRequest;
import com.selfutil.travelmanager.trip.dto.response.PlaceResponse;
import com.selfutil.travelmanager.trip.service.PlaceService;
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

import java.time.Instant;
import java.util.List;

import static com.selfutil.travelmanager.trip.util.AuthUtils.currentUserId;

/**
 * Layer: controller ({@code /api/v1/trips/{tripId}/places}). Place CRUD (create + filtered
 * listing) — all delegate to {@link PlaceService}. Requires a valid JWT (see
 * {@code SecurityConfig}).
 */
@RestController
@RequestMapping("/api/v1/trips/{tripId}/places")
public class PlaceController {

    private final PlaceService placeService;

    public PlaceController(PlaceService placeService) {
        this.placeService = placeService;
    }

    /**
     * {@code POST /api/v1/trips/{tripId}/places} — creates a place manually
     * ({@code createdFrom = MANUAL}). Called from PlaceForm in web-app's TripDetailPage
     * "Địa điểm" tab / mobile-app's PlaceFormScreen, when the user submits the "add place" form.
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must be a trip member
     * @param tripId         the trip to add the place to
     * @param request        {@code {name, note?, googleMapsUrl}}
     * @return {@code 201} with the created {@link PlaceResponse};
     *         {@code 404} if the trip doesn't exist or the caller isn't a member
     */
    @PostMapping
    public ResponseEntity<PlaceResponse> createPlace(Authentication authentication,
                                                       @PathVariable Long tripId,
                                                       @Valid @RequestBody CreatePlaceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(placeService.createPlace(tripId, currentUserId(authentication), request));
    }

    /**
     * {@code GET /api/v1/trips/{tripId}/places?fromDate=&toDate=} — lists places, filtered
     * by their "effective timestamp" (see {@code PlaceService#filter} for what that means
     * for expense-linked places). Called from PlaceList + PlaceFilterBar in web-app's
     * "Địa điểm" tab / mobile-app's PlaceListScreen, on load and whenever the date filter changes.
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must be a trip member
     * @param tripId         the trip whose places to list
     * @param fromDate       inclusive lower bound (ISO-8601 datetime), optional
     * @param toDate         inclusive upper bound (ISO-8601 datetime), optional
     * @return {@code 200} with the matching {@link PlaceResponse} list, newest first;
     *         {@code 404} if the trip doesn't exist or the caller isn't a member
     */
    @GetMapping
    public ResponseEntity<List<PlaceResponse>> filter(
            Authentication authentication,
            @PathVariable Long tripId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate) {
        return ResponseEntity.ok(placeService.filter(tripId, currentUserId(authentication), fromDate, toDate));
    }
}
