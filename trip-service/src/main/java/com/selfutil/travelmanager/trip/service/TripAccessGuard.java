package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.entity.Trip;
import com.selfutil.travelmanager.trip.exception.TripNotFoundException;
import com.selfutil.travelmanager.trip.repository.TripMemberRepository;
import com.selfutil.travelmanager.trip.repository.TripRepository;
import org.springframework.stereotype.Component;

/**
 * Layer: service (shared component). The single authorization check used by every other
 * service that operates on a specific trip (expenses, places, notes, settlement) — chỉ
 * thành viên của chuyến đi mới được xem/sửa chi tiêu, địa điểm, công nợ của chuyến đi đó
 * (trip-service/CLAUDE.md §6). Extracted here rather than duplicated in each service so the
 * "member or 404" rule is defined and tested in exactly one place.
 */
@Component
public class TripAccessGuard {

    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;

    public TripAccessGuard(TripRepository tripRepository, TripMemberRepository tripMemberRepository) {
        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
    }

    /**
     * Called at the start of nearly every service method that touches trip data. Loads the
     * trip if it exists and {@code userId} is one of its members; otherwise fails the same
     * way for both "trip doesn't exist" and "trip exists but I'm not a member", so a
     * non-member can never distinguish the two (never leaks trip existence).
     *
     * @param tripId the trip being accessed
     * @param userId the caller's user id, from their JWT
     * @return the loaded {@link Trip}
     * @throws TripNotFoundException if the trip doesn't exist, or {@code userId} is not a member of it
     */
    public Trip requireMembership(Long tripId, Long userId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new TripNotFoundException("Không tìm thấy chuyến đi"));
        if (!tripMemberRepository.existsByTripIdAndUserId(tripId, userId)) {
            throw new TripNotFoundException("Không tìm thấy chuyến đi");
        }
        return trip;
    }
}
