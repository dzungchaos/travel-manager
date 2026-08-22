package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.ExpenseSplit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ExpenseSplitRepository extends JpaRepository<ExpenseSplit, Long> {

    List<ExpenseSplit> findByExpenseId(Long expenseId);

    @Query("""
            SELECT s FROM ExpenseSplit s WHERE s.expenseId IN
            (SELECT e.id FROM Expense e WHERE e.tripId = :tripId)
            """)
    List<ExpenseSplit> findByTripId(@Param("tripId") Long tripId);
}
