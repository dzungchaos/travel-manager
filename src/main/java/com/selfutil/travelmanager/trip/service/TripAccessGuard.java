package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.entity.Trip;
import com.selfutil.travelmanager.trip.exception.TripNotFoundException;
import com.selfutil.travelmanager.trip.repository.TripMemberRepository;
import com.selfutil.travelmanager.trip.repository.TripRepository;
import org.springframework.stereotype.Component;

/**
 * Shared membership check: chỉ thành viên của chuyến đi mới được xem/sửa chi tiêu,
 * địa điểm, công nợ của chuyến đi đó (trip-service/CLAUDE.md §6).
 */
@Component
public class TripAccessGuard {

    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;

    public TripAccessGuard(TripRepository tripRepository, TripMemberRepository tripMemberRepository) {
        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
    }

    /** Returns the trip if it exists AND userId is a member; otherwise 404 (never leaks existence). */
    public Trip requireMembership(Long tripId, Long userId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new TripNotFoundException("Không tìm thấy chuyến đi"));
        if (!tripMemberRepository.existsByTripIdAndUserId(tripId, userId)) {
            throw new TripNotFoundException("Không tìm thấy chuyến đi");
        }
        return trip;
    }
}
