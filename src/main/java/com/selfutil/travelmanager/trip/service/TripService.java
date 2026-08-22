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

    @Transactional(readOnly = true)
    public List<TripResponse> search(Long userId, TripFilterRequest filter) {
        Specification<Trip> spec = Specification.allOf(TripSpecifications.memberIs(userId))
                .and(TripSpecifications.nameContains(filter.name()))
                .and(TripSpecifications.overlaps(filter.startDate(), filter.endDate()));

        return tripRepository.findAll(spec).stream()
                .map(trip -> toResponse(trip, tripMemberRepository.findByTripId(trip.getId()).size()))
                .toList();
    }

    @Transactional(readOnly = true)
    public TripResponse getTrip(Long userId, Long tripId) {
        Trip trip = tripAccessGuard.requireMembership(tripId, userId);
        return toResponse(trip, tripMemberRepository.findByTripId(tripId).size());
    }

    private TripResponse toResponse(Trip trip, int memberCount) {
        return new TripResponse(
                trip.getId(), trip.getName(), trip.getStartDate(), trip.getEndDate(),
                trip.getDefaultCurrency(), trip.getOwnerId(), memberCount, trip.getCreatedAt());
    }
}
