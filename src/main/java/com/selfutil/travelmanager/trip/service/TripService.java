package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.dto.request.CreateTripRequest;
import com.selfutil.travelmanager.trip.dto.request.TripFilterRequest;
import com.selfutil.travelmanager.trip.dto.response.TripResponse;
import com.selfutil.travelmanager.trip.entity.Trip;
import com.selfutil.travelmanager.trip.entity.TripMember;
import com.selfutil.travelmanager.trip.repository.TripMemberRepository;
import com.selfutil.travelmanager.trip.repository.TripRepository;
import com.selfutil.travelmanager.trip.repository.TripSpecifications;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * Layer: service. Trip lifecycle: create, search/filter, and read a single trip's details.
 * Member management lives in {@link TripMemberService}; expenses, places, notes and
 * settlement each have their own service, all guarded by {@link TripAccessGuard}.
 */
@Service
public class TripService {

    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;
    private final TripAccessGuard tripAccessGuard;

    public TripService(TripRepository tripRepository,
                        TripMemberRepository tripMemberRepository,
                        TripAccessGuard tripAccessGuard) {
        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
        this.tripAccessGuard = tripAccessGuard;
    }

    /**
     * Called by {@code POST /api/v1/trips} (CreateTripPage in web-app / CreateTripScreen in
     * mobile-app). Creates the trip and immediately adds {@code ownerId} as its first
     * {@link TripMember} — the creator never needs a separate "add me" step.
     *
     * @param ownerId the creator's user id, from their JWT
     * @param request trip name/dates/default currency
     * @return the created trip, with {@code memberCount = 1}
     */
    @Transactional
    public TripResponse createTrip(Long ownerId, CreateTripRequest request) {
        Trip trip = Trip.builder()
                .name(request.name())
                .startDate(request.startDate())
                .endDate(request.endDate())
                .defaultCurrency(request.defaultCurrency().toUpperCase(Locale.ROOT))
                .ownerId(ownerId)
                .build();
        trip = tripRepository.save(trip);

        tripMemberRepository.save(TripMember.builder().tripId(trip.getId()).userId(ownerId).build());

        return toResponse(trip, 1);
    }

    /**
     * Called by {@code GET /api/v1/trips?name=&startDate=&endDate=} (TripListPage in
     * web-app / TripListScreen in mobile-app). Always scoped to trips the caller is a
     * member of — this is not a global trip search. See {@link TripSpecifications} for how
     * the optional name/date filters are combined.
     *
     * @param userId the caller's user id, from their JWT
     * @param filter optional name substring and date-range overlap filters
     * @return matching trips the caller is a member of, each with its current member count
     */
    @Transactional(readOnly = true)
    public List<TripResponse> search(Long userId, TripFilterRequest filter) {
        Specification<Trip> spec = Specification.allOf(TripSpecifications.memberIs(userId))
                .and(TripSpecifications.nameContains(filter.name()))
                .and(TripSpecifications.overlaps(filter.startDate(), filter.endDate()));

        return tripRepository.findAll(spec).stream()
                .map(trip -> toResponse(trip, tripMemberRepository.findByTripId(trip.getId()).size()))
                .toList();
    }

    /**
     * Called by {@code GET /api/v1/trips/{tripId}} (TripDetailPage / TripDetailScreen,
     * loaded when the user opens a trip from the trip list).
     *
     * @param userId the caller's user id, from their JWT — must be a member of the trip
     * @param tripId the trip to fetch
     * @return the trip's details with its current member count
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member (404 either way)
     */
    @Transactional(readOnly = true)
    public TripResponse getTrip(Long userId, Long tripId) {
        Trip trip = tripAccessGuard.requireMembership(tripId, userId);
        return toResponse(trip, tripMemberRepository.findByTripId(tripId).size());
    }

    /** Maps a {@link Trip} entity plus a separately-computed member count to the API's {@link TripResponse}. */
    private TripResponse toResponse(Trip trip, int memberCount) {
        return new TripResponse(
                trip.getId(), trip.getName(), trip.getStartDate(), trip.getEndDate(),
                trip.getDefaultCurrency(), trip.getOwnerId(), memberCount, trip.getCreatedAt());
    }
}
