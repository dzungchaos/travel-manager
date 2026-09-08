package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.TripNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Layer: repository. Spring Data JPA repository for {@link TripNote}. */
public interface TripNoteRepository extends JpaRepository<TripNote, Long> {

    /** Every note of one trip, newest first — matches {@code GET /notes}'s documented ordering ("mới nhất trước"). */
    List<TripNote> findByTripIdOrderByCreatedAtDesc(Long tripId);
}
