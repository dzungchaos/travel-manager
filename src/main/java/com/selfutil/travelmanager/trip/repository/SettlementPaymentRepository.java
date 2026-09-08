package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.SettlementPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Layer: repository. Spring Data JPA repository for {@link SettlementPayment}. */
public interface SettlementPaymentRepository extends JpaRepository<SettlementPayment, Long> {

    /**
     * Every confirmed payment recorded for one trip, unfiltered. Used by
     * {@code SettlementService} to net confirmed payments into each member's balance before
     * running the netting algorithm — see that class's Javadoc.
     */
    List<SettlementPayment> findByTripId(Long tripId);
}
