package com.selfutil.travelmanager.finance.repository;

import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Extends JpaSpecificationExecutor so the list screen's optional filters compose as Specifications
 * (see TransactionSpecifications) instead of one JPQL string full of `:param IS NULL OR ...`
 * branches — PostgreSQL cannot infer a bare parameter's type in that comparison and fails at
 * runtime with "could not determine data type of parameter".
 */
public interface MoneyTransactionRepository
        extends JpaRepository<MoneyTransaction, UUID>, JpaSpecificationExecutor<MoneyTransaction> {

    /** Delta pull: soft-deleted rows included on purpose, so other devices learn about deletions. */
    List<MoneyTransaction> findByUserIdAndUpdatedAtGreaterThan(Long userId, Instant since);

    List<MoneyTransaction> findByUserId(Long userId);

    /** Scoped by user so one user can never read or overwrite another's row by guessing a UUID. */
    Optional<MoneyTransaction> findByIdAndUserId(UUID id, Long userId);
}
