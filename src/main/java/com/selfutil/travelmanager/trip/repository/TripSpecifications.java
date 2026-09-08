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
 * Layer: repository (query building). Built with the Criteria API instead of a JPQL
 * "(:param IS NULL OR field = :param)" query: Postgres's JDBC driver cannot infer a bind
 * parameter's type when it's only ever compared to NULL for an absent filter, which fails
 * at prepare time with "could not determine data type of parameter" (SQLState 42P18). Each
 * factory method here always returns a usable Specification (never null — this Spring Data
 * version's Specification.and() rejects a null argument) whose lambda itself returns a null
 * Predicate when the filter is absent, which the Criteria API treats as "no restriction".
 * Used by {@code TripService#search} to build {@code GET /api/v1/trips}'s filters.
 */
public final class TripSpecifications {

    private TripSpecifications() {
    }

    /**
     * Restricts to trips where {@code userId} has a {@link TripMember} row — i.e. the trips
     * the caller can see. Always applied (never optional), unlike the other two filters
     * below, since {@code GET /api/v1/trips} only ever searches the caller's own trips.
     *
     * @param userId the caller's user id
     * @return a specification matching trips {@code userId} is a member of
     */
    public static Specification<Trip> memberIs(Long userId) {
        return (root, query, cb) -> {
            Subquery<Long> subquery = query.subquery(Long.class);
            var tripMember = subquery.from(TripMember.class);
            subquery.select(tripMember.get("tripId")).where(cb.equal(tripMember.get("userId"), userId));
            return root.get("id").in(subquery);
        };
    }

    /**
     * Case-insensitive substring filter on trip name.
     *
     * @param name the search text, or {@code null}/blank for "no filter" (matches everything)
     * @return a specification matching trips whose name contains {@code name}, ignoring case
     */
    public static Specification<Trip> nameContains(String name) {
        if (name == null || name.isBlank()) {
            return (root, query, cb) -> null;
        }
        String needle = "%" + name.toLowerCase(Locale.ROOT) + "%";
        return (root, query, cb) -> cb.like(cb.lower(root.get("name")), needle);
    }

    /**
     * Restricts to trips whose own date range [{@code startDate}, {@code endDate}] overlaps
     * the given range — i.e. {@code trip.endDate >= startDate AND trip.startDate <= endDate},
     * with either bound simply omitted from the predicate when {@code null}.
     *
     * @param startDate lower bound of the search range, or {@code null} for no lower bound
     * @param endDate   upper bound of the search range, or {@code null} for no upper bound
     * @return a specification matching trips overlapping the given range; matches everything
     *         if both bounds are {@code null}
     */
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
