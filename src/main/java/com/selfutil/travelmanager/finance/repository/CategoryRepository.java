package com.selfutil.travelmanager.finance.repository;

import com.selfutil.travelmanager.finance.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository layer: Spring Data JPA access to the {@code category} table.
 */
public interface CategoryRepository extends JpaRepository<Category, UUID> {

    /**
     * Everything the user can currently pick from in a category list/picker.
     *
     * @param userId owner to scope the query to.
     * @return the user's non-deleted categories, ordered alphabetically by name.
     */
    List<Category> findByUserIdAndDeletedAtIsNullOrderByNameAsc(Long userId);

    /**
     * Delta pull for the sync protocol: everything the server has recorded as changed for this
     * user since {@code since} — including soft-deleted rows, so other devices learn about
     * deletions too (a plain "active only" query would let a delete silently vanish for devices
     * that pull after it happened).
     *
     * @param userId owner to scope the query to.
     * @param since  exclusive lower bound on {@code updatedAt} (the server-clock watermark, never
     *               the client clock — see {@link com.selfutil.travelmanager.finance.entity.SyncableEntity}).
     * @return categories with {@code updatedAt > since} for this user, deleted or not.
     */
    List<Category> findByUserIdAndUpdatedAtGreaterThan(Long userId, Instant since);

    /**
     * @param userId owner to scope the query to.
     * @return every category for this user, deleted or not — used by {@code SummaryService} so a
     * deleted category's name/icon can still be resolved for historical transactions.
     */
    List<Category> findByUserId(Long userId);

    /**
     * Scoped by user so one user can never read or overwrite another's row by guessing a UUID.
     *
     * @param id     category id.
     * @param userId owner the category must belong to.
     * @return the category if it exists and belongs to {@code userId}, otherwise empty.
     */
    Optional<Category> findByIdAndUserId(UUID id, Long userId);

    /**
     * @param userId user to check.
     * @return {@code true} if this user has at least one category row (deleted or not) — used by
     * {@code CategoryService#listCategories} to decide whether to seed the default set, so a user
     * who deliberately deleted every category is not resurrected into having them again.
     */
    boolean existsByUserId(Long userId);
}
