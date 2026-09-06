package com.selfutil.travelmanager.finance.repository;

import com.selfutil.travelmanager.finance.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    /** Everything the user can currently pick from — soft-deleted rows excluded. */
    List<Category> findByUserIdAndDeletedAtIsNullOrderByNameAsc(Long userId);

    /** Delta pull: includes soft-deleted rows so other devices learn about deletions too. */
    List<Category> findByUserIdAndUpdatedAtGreaterThan(Long userId, Instant since);

    List<Category> findByUserId(Long userId);

    /** Scoped by user so one user can never read or overwrite another's row by guessing a UUID. */
    Optional<Category> findByIdAndUserId(UUID id, Long userId);

    boolean existsByUserId(Long userId);
}
