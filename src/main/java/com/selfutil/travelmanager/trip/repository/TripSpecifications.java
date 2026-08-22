package com.selfutil.travelmanager.trip.repository;

import com.selfutil.travelmanager.trip.entity.Trip;
import com.selfutil.travelmanager.trip.entity.TripMember;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Built with the Criteria API instead of a JPQL "(:param IS NULL OR field = :param)" query:
 * Postgres's JDBC driver cannot infer a bind parameter's type when it's only ever compared
 * to NULL for an absent filter, which fails at prepare time with "could not determine data
 * type of parameter" (SQLState 42P18). Each factory method here always returns a usable
 * Specification (never null — this Spring Data version's Specification.and() rejects a null
 * argument) whose lambda itself returns a null Predicate when the filter is absent, which the
 * Criteria API treats as "no restriction".
 */
public final class TripSpecifications {

    private TripSpecifications() {
    }

    public static Specification<Trip> memberIs(Long userId) {
        return (root, query, cb) -> {
            Subquery<Long> subquery = query.subquery(Long.class);
            var tripMember = subquery.from(TripMember.class);
            subquery.select(tripMember.get("tripId")).where(cb.equal(tripMember.get("userId"), userId));
            return root.get("id").in(subquery);
        };
    }

    public static Specification<Trip> nameContains(String name) {
        if (name == null || name.isBlank()) {
            return (root, query, cb) -> null;
        }
        String needle = "%" + name.toLowerCase(Locale.ROOT) + "%";
        return (root, query, cb) -> cb.like(cb.lower(root.get("name")), needle);
    }

    public static Specification<Trip> overlaps(LocalDate startDate, LocalDate endDate) {
        if (startDate == null && endDate == null) {
            return (root, query, cb) -> null;
        }
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("endDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("startDate"), endDate));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
