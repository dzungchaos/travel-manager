package com.selfutil.travelmanager.finance.repository;

import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.UUID;

/**
 * Composable predicates for the transaction list. Each filter is its own named method, so adding
 * one later (an amount range, a text search over notes) means adding a method and one `.and(...)`
 * — not rewriting a query string.
 *
 * A null argument means "don't filter on this", expressed by returning a no-op predicate rather
 * than by embedding `:param IS NULL` in SQL, which PostgreSQL rejects for untyped parameters.
 */
public final class TransactionSpecifications {

    private TransactionSpecifications() {
    }

    /** Always applied: a user only ever sees their own, non-deleted rows. */
    public static Specification<MoneyTransaction> ownedAndVisible(Long userId) {
        return (root, query, cb) -> cb.and(
                cb.equal(root.get("userId"), userId),
                cb.isNull(root.get("deletedAt")));
    }

    public static Specification<MoneyTransaction> occurredFrom(Instant from) {
        return (root, query, cb) ->
                from == null ? cb.conjunction() : cb.greaterThanOrEqualTo(root.get("occurredAt"), from);
    }

    public static Specification<MoneyTransaction> occurredTo(Instant to) {
        return (root, query, cb) ->
                to == null ? cb.conjunction() : cb.lessThanOrEqualTo(root.get("occurredAt"), to);
    }

    public static Specification<MoneyTransaction> hasKind(TransactionKind kind) {
        return (root, query, cb) -> kind == null ? cb.conjunction() : cb.equal(root.get("kind"), kind);
    }

    public static Specification<MoneyTransaction> hasCategory(UUID categoryId) {
        return (root, query, cb) ->
                categoryId == null ? cb.conjunction() : cb.equal(root.get("categoryId"), categoryId);
    }

    /** The full filter used by both the list screen and the summary. */
    public static Specification<MoneyTransaction> matching(Long userId, Instant from, Instant to,
                                                            TransactionKind kind, UUID categoryId) {
        return ownedAndVisible(userId)
                .and(occurredFrom(from))
                .and(occurredTo(to))
                .and(hasKind(kind))
                .and(hasCategory(categoryId));
    }
}
