package com.selfutil.travelmanager.finance.repository;

import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.UUID;

/**
 * Repository-layer helper: composable {@link Specification} predicates for the transaction list
 * and summary queries, used by {@code TransactionService#search} and {@code
 * SummaryService#summarise} via {@link MoneyTransactionRepository}.
 *
 * <p>Each filter is its own named method, so adding one later (an amount range, a text search
 * over notes) means adding a method and one {@code .and(...)} in {@link #matching} — not
 * rewriting a query string.
 *
 * <p>A {@code null} argument means "don't filter on this", expressed by returning a no-op
 * predicate ({@code cb.conjunction()}) rather than by embedding {@code :param IS NULL} in JPQL,
 * which PostgreSQL rejects at runtime for untyped parameters (see {@link
 * MoneyTransactionRepository}'s class Javadoc for the exact failure this replaced).
 */
public final class TransactionSpecifications {

    private TransactionSpecifications() {
    }

    /**
     * Always applied, unconditionally: a user only ever sees their own, non-deleted rows.
     *
     * @param userId owner to restrict to.
     * @return predicate matching rows owned by {@code userId} with {@code deletedAt IS NULL}.
     */
    public static Specification<MoneyTransaction> ownedAndVisible(Long userId) {
        return (root, query, cb) -> cb.and(
                cb.equal(root.get("userId"), userId),
                cb.isNull(root.get("deletedAt")));
    }

    /**
     * @param from inclusive lower bound on {@code occurredAt}, or {@code null} for no lower bound.
     * @return a matching predicate, or a no-op predicate if {@code from} is {@code null}.
     */
    public static Specification<MoneyTransaction> occurredFrom(Instant from) {
        return (root, query, cb) ->
                from == null ? cb.conjunction() : cb.greaterThanOrEqualTo(root.get("occurredAt"), from);
    }

    /**
     * @param to inclusive upper bound on {@code occurredAt}, or {@code null} for no upper bound.
     * @return a matching predicate, or a no-op predicate if {@code to} is {@code null}.
     */
    public static Specification<MoneyTransaction> occurredTo(Instant to) {
        return (root, query, cb) ->
                to == null ? cb.conjunction() : cb.lessThanOrEqualTo(root.get("occurredAt"), to);
    }

    /**
     * @param kind restrict to this income/expense kind, or {@code null} for both.
     * @return a matching predicate, or a no-op predicate if {@code kind} is {@code null}.
     */
    public static Specification<MoneyTransaction> hasKind(TransactionKind kind) {
        return (root, query, cb) -> kind == null ? cb.conjunction() : cb.equal(root.get("kind"), kind);
    }

    /**
     * @param categoryId restrict to this category, or {@code null} for all categories.
     * @return a matching predicate, or a no-op predicate if {@code categoryId} is {@code null}.
     */
    public static Specification<MoneyTransaction> hasCategory(UUID categoryId) {
        return (root, query, cb) ->
                categoryId == null ? cb.conjunction() : cb.equal(root.get("categoryId"), categoryId);
    }

    /**
     * The full filter used by both the list screen ({@code TransactionService#search}) and the
     * summary ({@code SummaryService#summarise}, which always passes {@code null} for {@code
     * kind} and {@code categoryId} to aggregate across all of them).
     *
     * @param userId     owner to restrict to; always applied.
     * @param from       inclusive lower bound on {@code occurredAt}, or {@code null}.
     * @param to         inclusive upper bound on {@code occurredAt}, or {@code null}.
     * @param kind       restrict to income or expense, or {@code null} for both.
     * @param categoryId restrict to one category, or {@code null} for all.
     * @return the combined predicate: owned, visible, and matching every non-null filter.
     */
    public static Specification<MoneyTransaction> matching(Long userId, Instant from, Instant to,
                                                            TransactionKind kind, UUID categoryId) {
        return ownedAndVisible(userId)
                .and(occurredFrom(from))
                .and(occurredTo(to))
                .and(hasKind(kind))
                .and(hasCategory(categoryId));
    }
}
