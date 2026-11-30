package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.Expense;
import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;

/**
 * Layer: repository (query building). See {@link TripSpecifications} for why this uses the
 * Criteria API instead of JPQL. Used by {@code ExpenseService#filter} to build
 * {@code GET /api/v1/trips/{tripId}/expenses}'s filters.
 */
public final class ExpenseSpecifications {

    private ExpenseSpecifications() {
    }

    /**
     * Restricts to expenses of one trip. Always applied (never optional) — every expense
     * query in this service is scoped to a single trip.
     *
     * @param tripId the trip to restrict to
     * @return a specification matching expenses of {@code tripId}
     */
    public static Specification<Expense> tripIs(Long tripId) {
        return (root, query, cb) -> cb.equal(root.get("tripId"), tripId);
    }

    /**
     * @param category the category to filter by, or {@code null} for "no filter" (matches every category)
     * @return a specification matching expenses of exactly {@code category}
     */
    public static Specification<Expense> categoryIs(ExpenseCategory category) {
        if (category == null) {
            return (root, query, cb) -> null;
        }
        return (root, query, cb) -> cb.equal(root.get("category"), category);
    }

    /**
     * Restricts to expenses whose {@code spentAt} falls within [{@code fromDate}, {@code toDate}],
     * with either bound simply omitted from the predicate when {@code null}.
     *
     * @param fromDate lower (inclusive) bound, or {@code null} for no lower bound
     * @param toDate   upper (inclusive) bound, or {@code null} for no upper bound
     * @return a specification matching expenses spent within the given range; matches
     *         everything if both bounds are {@code null}
     */
    public static Specification<Expense> spentBetween(Instant fromDate, Instant toDate) {
        if (fromDate == null && toDate == null) {
            return (root, query, cb) -> null;
        }
        return (root, query, cb) -> {
            if (fromDate != null && toDate != null) {
                return cb.between(root.get("spentAt"), fromDate, toDate);
            }
            return fromDate != null
                    ? cb.greaterThanOrEqualTo(root.get("spentAt"), fromDate)
                    : cb.lessThanOrEqualTo(root.get("spentAt"), toDate);
        };
    }
}
