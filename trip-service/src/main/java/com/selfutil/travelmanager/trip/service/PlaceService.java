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

/**
 * Layer: service. Place CRUD (create + filtered listing; no update/delete endpoint exists
 * yet) and the two entry points {@link ExpenseService} uses when an expense links a place —
 * {@link #requirePlace} (an existing place) and {@link #createFromExpense} (a brand-new one).
 */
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

    /**
     * Called by {@code POST /api/v1/trips/{tripId}/places} (PlaceForm in web-app's
     * TripDetailPage "Địa điểm" tab / PlaceFormScreen in mobile-app). Always created with
     * {@link PlaceSource#MANUAL} — the {@link PlaceSource#EXPENSE} path only ever goes
     * through {@link #createFromExpense}.
     *
     * @param tripId the trip to add the place to
     * @param userId the caller's user id, from their JWT — must be a trip member
     * @param request place name/note/Google Maps URL
     * @return the created place
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member
     */
    @Transactional
    public PlaceResponse createPlace(Long tripId, Long userId, CreatePlaceRequest request) {
        tripAccessGuard.requireMembership(tripId, userId);
        Place place = placeRepository.save(buildPlace(tripId, request, PlaceSource.MANUAL));
        return toResponse(place);
    }

    /**
     * Called by {@link ExpenseService#createExpense} when the client submits an expense
     * with a brand-new place embedded (the {@code newPlace} field of
     * {@code CreateExpenseRequest}) instead of an existing {@code placeId}. Package-private:
     * not exposed as its own endpoint, only reachable through the create-expense flow.
     *
     * @param tripId  the trip to add the place to (already validated as a member request by the caller)
     * @param request place name/note/Google Maps URL
     * @return the created place, with {@code createdFrom = EXPENSE}
     */
    Place createFromExpense(Long tripId, CreatePlaceRequest request) {
        return placeRepository.save(buildPlace(tripId, request, PlaceSource.EXPENSE));
    }

    /**
     * Called by {@link ExpenseService#createExpense} when the client references an existing
     * place by id ({@code placeId}) rather than embedding a new one. Package-private: only
     * used internally, not its own endpoint.
     *
     * @param tripId  the trip the place must belong to
     * @param placeId the place id referenced by the expense
     * @return the existing place
     * @throws PlaceNotFoundException if no place with this id exists in this trip
     */
    Place requirePlace(Long tripId, Long placeId) {
        return placeRepository.findById(placeId)
                .filter(p -> p.getTripId().equals(tripId))
                .orElseThrow(() -> new PlaceNotFoundException("Không tìm thấy địa điểm"));
    }

    /**
     * Called by {@code GET /api/v1/trips/{tripId}/places?fromDate=&toDate=} (PlaceList +
     * PlaceFilterBar in web-app's "Địa điểm" tab / PlaceListScreen in mobile-app).
     *
     * <p>Places are filtered by an "effective timestamp" rather than uniformly by their own
     * {@code createdAt}: a manually-created place uses its own {@code createdAt}, but a
     * place created alongside an expense uses that expense's {@code spentAt} instead — the
     * user thinks of "when I was at this place" as the expense date, not the moment the row
     * was inserted (docs/CLAUDE.md §6.5). See {@link #effectiveTimestamp}. If more than one
     * expense happens to link the same place, the earliest {@code spentAt} among them is
     * used (see {@link #earliest}), so the place still shows up under a date filter that
     * only covers its first visit.
     *
     * @param tripId   the trip whose places to list
     * @param userId   the caller's user id, from their JWT — must be a trip member
     * @param fromDate inclusive lower bound on effective timestamp, or {@code null} for no lower bound
     * @param toDate   inclusive upper bound on effective timestamp, or {@code null} for no upper bound
     * @return matching places, newest ({@code createdAt}) first
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member
     */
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

    /** The timestamp {@link #filter} treats as "when this place happened" — see that method's Javadoc. */
    private Instant effectiveTimestamp(Place place, Map<Long, Instant> spentAtByPlaceId) {
        if (place.getCreatedFrom() == PlaceSource.EXPENSE) {
            return spentAtByPlaceId.getOrDefault(place.getId(), place.getCreatedAt());
        }
        return place.getCreatedAt();
    }

    /** Merge function for {@link #filter}'s {@code spentAt}-by-place map: when multiple expenses link the same place, keep the earliest date. */
    private static BinaryOperator<Instant> earliest() {
        return (a, b) -> a.isBefore(b) ? a : b;
    }

    /** Shared entity-building step for both {@link #createPlace} and {@link #createFromExpense}. */
    private Place buildPlace(Long tripId, CreatePlaceRequest request, PlaceSource source) {
        return Place.builder()
                .tripId(tripId)
                .name(request.name())
                .note(request.note())
                .googleMapsUrl(request.googleMapsUrl())
                .createdFrom(source)
                .build();
    }

    /** Maps a {@link Place} entity to the API's {@link PlaceResponse}. */
    private PlaceResponse toResponse(Place place) {
        return new PlaceResponse(
                place.getId(), place.getTripId(), place.getName(), place.getNote(),
                place.getGoogleMapsUrl(), place.getCreatedFrom(), place.getCreatedAt());
    }
}
