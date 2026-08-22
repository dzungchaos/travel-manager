package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.dto.request.CreatePlaceRequest;
import com.selfutil.travelmanager.trip.dto.response.PlaceResponse;
import com.selfutil.travelmanager.trip.entity.Expense;
import com.selfutil.travelmanager.trip.entity.Place;
import com.selfutil.travelmanager.trip.entity.enums.PlaceSource;
import com.selfutil.travelmanager.trip.exception.PlaceNotFoundException;
import com.selfutil.travelmanager.trip.repository.ExpenseRepository;
import com.selfutil.travelmanager.trip.repository.PlaceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;

@Service
public class PlaceService {

    private final TripAccessGuard tripAccessGuard;
    private final PlaceRepository placeRepository;
    private final ExpenseRepository expenseRepository;

    public PlaceService(TripAccessGuard tripAccessGuard, PlaceRepository placeRepository,
                         ExpenseRepository expenseRepository) {
        this.tripAccessGuard = tripAccessGuard;
        this.placeRepository = placeRepository;
        this.expenseRepository = expenseRepository;
    }

    @Transactional
    public PlaceResponse createPlace(Long tripId, Long userId, CreatePlaceRequest request) {
        tripAccessGuard.requireMembership(tripId, userId);
        Place place = placeRepository.save(buildPlace(tripId, request, PlaceSource.MANUAL));
        return toResponse(place);
    }

    /** Used by ExpenseService when a brand-new place is embedded in an expense creation request. */
    Place createFromExpense(Long tripId, CreatePlaceRequest request) {
        return placeRepository.save(buildPlace(tripId, request, PlaceSource.EXPENSE));
    }

    Place requirePlace(Long tripId, Long placeId) {
        return placeRepository.findById(placeId)
                .filter(p -> p.getTripId().equals(tripId))
                .orElseThrow(() -> new PlaceNotFoundException("Không tìm thấy địa điểm"));
    }

    @Transactional(readOnly = true)
    public List<PlaceResponse> filter(Long tripId, Long userId, Instant fromDate, Instant toDate) {
        tripAccessGuard.requireMembership(tripId, userId);

        List<Place> places = placeRepository.findByTripId(tripId);
        // For places created from an expense, the relevant "creation time" for filtering is the
        // expense's spentAt, not the place row's own createdAt (trip-service/CLAUDE.md §5).
        Map<Long, Instant> spentAtByPlaceId = expenseRepository.findByTripId(tripId).stream()
                .filter(e -> e.getPlaceId() != null)
                .collect(Collectors.toMap(Expense::getPlaceId, Expense::getSpentAt, earliest()));

        return places.stream()
                .filter(place -> {
                    Instant effective = effectiveTimestamp(place, spentAtByPlaceId);
                    if (fromDate != null && effective.isBefore(fromDate)) {
                        return false;
                    }
                    return toDate == null || !effective.isAfter(toDate);
                })
                .sorted(Comparator.comparing(Place::getCreatedAt).reversed())
                .map(this::toResponse)
                .toList();
    }

    private Instant effectiveTimestamp(Place place, Map<Long, Instant> spentAtByPlaceId) {
        if (place.getCreatedFrom() == PlaceSource.EXPENSE) {
            return spentAtByPlaceId.getOrDefault(place.getId(), place.getCreatedAt());
        }
        return place.getCreatedAt();
    }

    private static BinaryOperator<Instant> earliest() {
        return (a, b) -> a.isBefore(b) ? a : b;
    }

    private Place buildPlace(Long tripId, CreatePlaceRequest request, PlaceSource source) {
        return Place.builder()
                .tripId(tripId)
                .name(request.name())
                .note(request.note())
                .googleMapsUrl(request.googleMapsUrl())
                .createdFrom(source)
                .build();
    }

    private PlaceResponse toResponse(Place place) {
        return new PlaceResponse(
                place.getId(), place.getTripId(), place.getName(), place.getNote(),
                place.getGoogleMapsUrl(), place.getCreatedFrom(), place.getCreatedAt());
    }
}
