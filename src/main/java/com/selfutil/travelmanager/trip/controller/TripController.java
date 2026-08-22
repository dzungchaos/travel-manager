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

@RestController
@RequestMapping("/api/v1/trips")
public class TripController {

    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    @PostMapping
    public ResponseEntity<TripResponse> createTrip(Authentication authentication,
                                                     @Valid @RequestBody CreateTripRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(tripService.createTrip(currentUserId(authentication), request));
    }

    @GetMapping
    public ResponseEntity<List<TripResponse>> search(
            Authentication authentication,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        var filter = new TripFilterRequest(name, startDate, endDate);
        return ResponseEntity.ok(tripService.search(currentUserId(authentication), filter));
    }

    @GetMapping("/{tripId}")
    public ResponseEntity<TripResponse> getTrip(Authentication authentication, @PathVariable Long tripId) {
        return ResponseEntity.ok(tripService.getTrip(currentUserId(authentication), tripId));
    }
}
