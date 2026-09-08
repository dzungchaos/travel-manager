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

/**
 * Layer: controller ({@code /api/v1/trips/{tripId}/members}). Trip membership endpoints —
 * all delegate to {@link TripMemberService}. Requires a valid JWT (see
 * {@code SecurityConfig}); also forwards the raw bearer token to user-service for the
 * friendship check and profile lookups (see {@code UserServiceClient}).
 */
@RestController
@RequestMapping("/api/v1/trips/{tripId}/members")
public class TripMemberController {

    private final TripMemberService tripMemberService;

    public TripMemberController(TripMemberService tripMemberService) {
        this.tripMemberService = tripMemberService;
    }

    /**
     * {@code POST /api/v1/trips/{tripId}/members} — adds an existing friend as a trip
     * member. Called from the "Thành viên" tab's add form in web-app's TripDetailPage
     * (TripMemberPicker component) / mobile-app's TripDetailScreen, when the user picks a
     * friend to add.
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must already be a trip member
     * @param tripId         the trip to add a member to
     * @param bearerToken    raw {@code Authorization} header, forwarded to user-service
     * @param request        {@code {friendUserId}}
     * @return {@code 201} with the added {@link TripMemberResponse};
     *         {@code 404} if the trip doesn't exist or the caller isn't a member;
     *         {@code 400} if {@code friendUserId} is already a member or not an accepted friend of the caller
     */
    @PostMapping
    public ResponseEntity<TripMemberResponse> addMember(Authentication authentication,
                                                          @PathVariable Long tripId,
                                                          @RequestHeader(HttpHeaders.AUTHORIZATION) String bearerToken,
                                                          @Valid @RequestBody AddTripMemberRequest request) {
        TripMemberResponse response = tripMemberService.addMember(
                tripId, currentUserId(authentication), bearerToken, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * {@code GET /api/v1/trips/{tripId}/members} — lists a trip's members. Called whenever
     * the "Thành viên" tab in web-app's TripDetailPage / mobile-app's TripDetailScreen loads
     * (also on every trip-detail load in mobile-app, which shows the member list inline).
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must be a trip member
     * @param tripId         the trip whose members to list
     * @param bearerToken    raw {@code Authorization} header, forwarded to user-service for
     *                       each member's display name/avatar
     * @return {@code 200} with the {@link TripMemberResponse} list;
     *         {@code 404} if the trip doesn't exist or the caller isn't a member
     */
    @GetMapping
    public ResponseEntity<List<TripMemberResponse>> listMembers(Authentication authentication,
                                                                  @PathVariable Long tripId,
                                                                  @RequestHeader(HttpHeaders.AUTHORIZATION) String bearerToken) {
        return ResponseEntity.ok(tripMemberService.listMembers(tripId, currentUserId(authentication), bearerToken));
    }
}
