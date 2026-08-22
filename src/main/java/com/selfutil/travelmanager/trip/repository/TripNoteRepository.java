package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.TripNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TripNoteRepository extends JpaRepository<TripNote, Long> {

    List<TripNote> findByTripIdOrderByCreatedAtDesc(Long tripId);
}
