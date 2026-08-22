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

    @Transactional(readOnly = true)
    public List<TripMemberResponse> listMembers(Long tripId, Long currentUserId, String bearerToken) {
        tripAccessGuard.requireMembership(tripId, currentUserId);

        return tripMemberRepository.findByTripId(tripId).stream()
                .map(member -> toResponse(member, userServiceClient.getUser(bearerToken, member.getUserId())))
                .toList();
    }

    private TripMemberResponse toResponse(TripMember member, UserSummary summary) {
        return new TripMemberResponse(member.getUserId(), summary.displayName(), summary.avatarUrl(), member.getJoinedAt());
    }
}
