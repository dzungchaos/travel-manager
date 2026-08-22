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

@RestController
@RequestMapping("/api/v1/trips/{tripId}/places")
public class PlaceController {

    private final PlaceService placeService;

    public PlaceController(PlaceService placeService) {
        this.placeService = placeService;
    }

    @PostMapping
    public ResponseEntity<PlaceResponse> createPlace(Authentication authentication,
                                                       @PathVariable Long tripId,
                                                       @Valid @RequestBody CreatePlaceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(placeService.createPlace(tripId, currentUserId(authentication), request));
    }

    @GetMapping
    public ResponseEntity<List<PlaceResponse>> filter(
            Authentication authentication,
            @PathVariable Long tripId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate) {
        return ResponseEntity.ok(placeService.filter(tripId, currentUserId(authentication), fromDate, toDate));
    }
}
