package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.SettlementPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SettlementPaymentRepository extends JpaRepository<SettlementPayment, Long> {

    List<SettlementPayment> findByTripId(Long tripId);
}
