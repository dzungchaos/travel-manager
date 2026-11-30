package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.Expense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

/** Layer: repository. Spring Data JPA repository for {@link Expense}. */
public interface ExpenseRepository extends JpaRepository<Expense, Long>, JpaSpecificationExecutor<Expense> {

    /**
     * All expenses of one trip, unfiltered and unsorted. Used wherever every expense is
     * needed regardless of category/date (settlement balance computation, Excel export) —
     * the category/date-filtered {@code GET /expenses} listing instead goes through
     * {@link org.springframework.data.jpa.domain.Specification}s built by
     * {@link ExpenseSpecifications} via the {@link JpaSpecificationExecutor} inherited above.
     */
    List<Expense> findByTripId(Long tripId);
}
