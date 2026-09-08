package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.Trip;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Layer: repository. Spring Data JPA repository for {@link Trip}. No custom derived-query
 * methods — {@code TripService#search} builds its filters as a
 * {@link org.springframework.data.jpa.domain.Specification} via {@link TripSpecifications}
 * instead (see that class's Javadoc for why JPQL "IS NULL" filters don't work here).
 */
public interface TripRepository extends JpaRepository<Trip, Long>, JpaSpecificationExecutor<Trip> {
}
