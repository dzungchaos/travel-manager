package com.selfutil.travelmanager.trip.controller;

import com.selfutil.travelmanager.trip.dto.request.AddTripMemberRequest;
import com.selfutil.travelmanager.trip.dto.response.TripMemberResponse;
import com.selfutil.travelmanager.trip.service.TripMemberService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.selfutil.travelmanager.trip.util.AuthUtils.currentUserId;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/members")
public class TripMemberController {

    private final TripMemberService tripMemberService;

    public TripMemberController(TripMemberService tripMemberService) {
        this.tripMemberService = tripMemberService;
    }

    @PostMapping
    public ResponseEntity<TripMemberResponse> addMember(Authentication authentication,
                                                          @PathVariable Long tripId,
                                                          @RequestHeader(HttpHeaders.AUTHORIZATION) String bearerToken,
                                                          @Valid @RequestBody AddTripMemberRequest request) {
        TripMemberResponse response = tripMemberService.addMember(
                tripId, currentUserId(authentication), bearerToken, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<TripMemberResponse>> listMembers(Authentication authentication,
                                                                  @PathVariable Long tripId,
                                                                  @RequestHeader(HttpHeaders.AUTHORIZATION) String bearerToken) {
        return ResponseEntity.ok(tripMemberService.listMembers(tripId, currentUserId(authentication), bearerToken));
    }
}
