package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.dto.request.AddTripMemberRequest;
import com.selfutil.travelmanager.trip.dto.response.TripMemberResponse;
import com.selfutil.travelmanager.trip.entity.TripMember;
import com.selfutil.travelmanager.trip.exception.NotFriendException;
import com.selfutil.travelmanager.trip.repository.TripMemberRepository;
import com.selfutil.travelmanager.trip.service.external.UserSummary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Layer: service. Adding and listing trip members. The friendship check that gates
 * membership is delegated to user-service via {@link UserServiceClient} — this service owns
 * no friendship data itself (docs/CLAUDE.md §1).
 */
@Service
public class TripMemberService {

    private final TripAccessGuard tripAccessGuard;
    private final TripMemberRepository tripMemberRepository;
    private final UserServiceClient userServiceClient;

    public TripMemberService(TripAccessGuard tripAccessGuard,
                              TripMemberRepository tripMemberRepository,
                              UserServiceClient userServiceClient) {
        this.tripAccessGuard = tripAccessGuard;
        this.tripMemberRepository = tripMemberRepository;
        this.userServiceClient = userServiceClient;
    }

    /**
     * Called by {@code POST /api/v1/trips/{tripId}/members} (the "Thành viên" tab's add
     * form in web-app's TripDetailPage / TripMemberPicker component in mobile-app's
     * TripDetailScreen). Only an existing trip member may add someone, and only if the
     * person being added is an accepted friend of the caller — checked live against
     * user-service (not cached), since friendship status can change at any time and a
     * stale "yes" here would be a real authorization bug.
     *
     * @param tripId        the trip to add a member to
     * @param currentUserId the caller's user id, from their JWT — must already be a trip member
     * @param bearerToken   the caller's raw {@code Authorization} header value, forwarded to
     *                      user-service for both the friendship check and the new member's profile lookup
     * @param request       the friend's user id to add
     * @return the newly added member, with display name/avatar resolved from user-service
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member
     * @throws IllegalArgumentException if {@code friendUserId} is already a member of this trip
     * @throws NotFriendException if {@code friendUserId} is not an accepted friend of the caller
     */
    @Transactional
    public TripMemberResponse addMember(Long tripId, Long currentUserId, String bearerToken,
                                         AddTripMemberRequest request) {
        tripAccessGuard.requireMembership(tripId, currentUserId);

        Long friendUserId = request.friendUserId();
        if (tripMemberRepository.existsByTripIdAndUserId(tripId, friendUserId)) {
            throw new IllegalArgumentException("Người này đã là thành viên của chuyến đi");
        }
        if (!userServiceClient.isFriend(bearerToken, friendUserId)) {
            throw new NotFriendException("Chỉ có thể thêm bạn bè vào chuyến đi");
        }

        TripMember member = tripMemberRepository.save(
                TripMember.builder().tripId(tripId).userId(friendUserId).build());

        UserSummary summary = userServiceClient.getUser(bearerToken, friendUserId);
        return toResponse(member, summary);
    }

    /**
     * Called by {@code GET /api/v1/trips/{tripId}/members} (the "Thành viên" tab in
     * web-app's TripDetailPage / TripDetailScreen in mobile-app, loaded whenever a trip's
     * detail view opens). Resolves each member's display name/avatar from user-service —
     * one lookup per member, each served from {@link UserServiceClient}'s 10-minute Redis
     * cache after the first request.
     *
     * @param tripId        the trip whose members to list
     * @param currentUserId the caller's user id, from their JWT — must be a trip member
     * @param bearerToken   the caller's raw {@code Authorization} header value, forwarded to
     *                      user-service for each member's profile lookup
     * @return every member of the trip, with display name/avatar
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member
     */
    @Transactional(readOnly = true)
    public List<TripMemberResponse> listMembers(Long tripId, Long currentUserId, String bearerToken) {
        tripAccessGuard.requireMembership(tripId, currentUserId);

        return tripMemberRepository.findByTripId(tripId).stream()
                .map(member -> toResponse(member, userServiceClient.getUser(bearerToken, member.getUserId())))
                .toList();
    }

    /** Maps a {@link TripMember} entity plus its resolved user-service profile to the API's {@link TripMemberResponse}. */
    private TripMemberResponse toResponse(TripMember member, UserSummary summary) {
        return new TripMemberResponse(member.getUserId(), summary.displayName(), summary.avatarUrl(), member.getJoinedAt());
    }
}
