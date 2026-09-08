package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.TripMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data JPA repository (layer: repository) for {@link TripMember} rows. */
public interface TripMemberRepository extends JpaRepository<TripMember, Long> {

    /** All members of one trip, in no particular guaranteed order. Used to build member lists and expense-split eligibility checks. */
    List<TripMember> findByTripId(Long tripId);

    /** Whether {@code userId} is a member of {@code tripId} — the core check behind {@link com.selfutil.travelmanager.trip.service.TripAccessGuard}. */
    boolean existsByTripIdAndUserId(Long tripId, Long userId);
}
