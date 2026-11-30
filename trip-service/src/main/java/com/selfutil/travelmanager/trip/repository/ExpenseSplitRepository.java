package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.ExpenseSplit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** Layer: repository. Spring Data JPA repository for {@link ExpenseSplit}. */
public interface ExpenseSplitRepository extends JpaRepository<ExpenseSplit, Long> {

    /** Every split belonging to one expense — its full breakdown of who owes what. */
    List<ExpenseSplit> findByExpenseId(Long expenseId);

    /**
     * Every split belonging to any expense of the given trip, in one query. Needed because
     * {@link ExpenseSplit} has no {@code tripId} column of its own (it only references
     * {@code expenseId}) — a derived-query method can't express "join through Expense", so
     * this uses an explicit JPQL subquery instead. Used by {@code ExpenseExportService} to
     * fetch every split for a trip's Excel export in one round trip rather than one query
     * per expense.
     *
     * @param tripId the trip whose expenses' splits to fetch
     * @return every split of every expense in the trip
     */
    @Query("""
            SELECT s FROM ExpenseSplit s WHERE s.expenseId IN
            (SELECT e.id FROM Expense e WHERE e.tripId = :tripId)
            """)
    List<ExpenseSplit> findByTripId(@Param("tripId") Long tripId);
}
