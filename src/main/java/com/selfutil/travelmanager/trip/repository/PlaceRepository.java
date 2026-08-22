package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.Place;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlaceRepository extends JpaRepository<Place, Long> {

    List<Place> findByTripId(Long tripId);
}
