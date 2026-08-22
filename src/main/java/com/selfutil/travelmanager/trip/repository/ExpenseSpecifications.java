package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.Expense;
import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;

/** See {@link TripSpecifications} for why this uses Criteria API instead of JPQL. */
public final class ExpenseSpecifications {

    private ExpenseSpecifications() {
    }

    public static Specification<Expense> tripIs(Long tripId) {
        return (root, query, cb) -> cb.equal(root.get("tripId"), tripId);
    }

    public static Specification<Expense> categoryIs(ExpenseCategory category) {
        if (category == null) {
            return (root, query, cb) -> null;
        }
        return (root, query, cb) -> cb.equal(root.get("category"), category);
    }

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
