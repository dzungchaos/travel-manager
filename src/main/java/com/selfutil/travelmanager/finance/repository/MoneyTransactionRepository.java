package com.selfutil.travelmanager.finance.repository;

import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository layer: Spring Data JPA access to the {@code money_transaction} table.
 *
 * <p>Extends {@link JpaSpecificationExecutor} so the list screen's optional filters compose as
 * {@link Specification}s (see {@link TransactionSpecifications}) instead of one JPQL string full
 * of {@code :param IS NULL OR ...} branches — PostgreSQL cannot infer a bare parameter's type in
 * that comparison and fails at runtime with {@code "could not determine data type of parameter"}
 * (a real bug hit during end-to-end verification of this service; see this repo's
 * {@code README.md}).
 */
public interface MoneyTransactionRepository
        extends JpaRepository<MoneyTransaction, UUID>, JpaSpecificationExecutor<MoneyTransaction> {

    /**
     * Delta pull for the sync protocol: everything the server has recorded as changed for this
     * user since {@code since} — soft-deleted rows included on purpose, so other devices learn
     * about deletions too.
     *
     * @param userId owner to scope the query to.
     * @param since  exclusive lower bound on {@code updatedAt} (the server-clock watermark, never
     *               the client clock — see {@link com.selfutil.travelmanager.finance.entity.SyncableEntity}).
     * @return transactions with {@code updatedAt > since} for this user, deleted or not.
     */
    List<MoneyTransaction> findByUserIdAndUpdatedAtGreaterThan(Long userId, Instant since);

    /**
     * @param userId owner to scope the query to.
     * @return every transaction for this user, deleted or not.
     */
    List<MoneyTransaction> findByUserId(Long userId);

    /**
     * Scoped by user so one user can never read or overwrite another's row by guessing a UUID.
     *
     * @param id     transaction id.
     * @param userId owner the transaction must belong to.
     * @return the transaction if it exists and belongs to {@code userId}, otherwise empty.
     */
    Optional<MoneyTransaction> findByIdAndUserId(UUID id, Long userId);
}
