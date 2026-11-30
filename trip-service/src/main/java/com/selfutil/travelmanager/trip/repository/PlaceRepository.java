package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.Place;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Layer: repository. Spring Data JPA repository for {@link Place}. */
public interface PlaceRepository extends JpaRepository<Place, Long> {

    /**
     * All places of one trip, unfiltered. Date-range filtering for {@code GET /places}
     * happens in {@code PlaceService#filter} rather than in the query, since a place
     * created from an expense needs to be filtered by that expense's {@code spentAt}
     * instead of its own {@code createdAt} — logic that doesn't map cleanly onto a single
     * derived query or {@code @Query}.
     */
    List<Place> findByTripId(Long tripId);
}
