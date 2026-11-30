package com.selfutil.travelmanager.finance.dto.response;

import com.selfutil.travelmanager.finance.entity.Category;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;

import java.time.Instant;
import java.util.UUID;

/**
 * DTO layer: response shape for a category, returned both by the plain CRUD endpoints ({@code
 * GET}/{@code POST}/{@code PUT /api/v1/finance/categories}) and, unchanged, as the pull half of
 * {@code POST /api/v1/finance/sync}.
 *
 * @param id        category id.
 * @param name      display name.
 * @param kind      income or expense.
 * @param icon      client icon identifier, or {@code null}.
 * @param updatedAt server-clock instant this row last changed; the client stores this as the
 *                  reference point for its own future comparisons but must not feed it back as
 *                  {@code SyncRequest.CategoryChange.updatedAt} (that field is the device clock —
 *                  see {@link com.selfutil.travelmanager.finance.entity.SyncableEntity}).
 * @param deletedAt non-null if this category has been deleted. Included so that a {@code /sync}
 *                  response can tell a device that a category it still has locally was deleted
 *                  elsewhere — the plain CRUD list endpoint never returns deleted rows in the
 *                  first place, so this is always {@code null} there.
 */
public record CategoryResponse(
        UUID id,
        String name,
        TransactionKind kind,
        String icon,
        Instant updatedAt,
        Instant deletedAt) {

    /**
     * @param category the entity to convert.
     * @return the response DTO for {@code category}.
     */
    public static CategoryResponse from(Category category) {
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getKind(),
                category.getIcon(),
                category.getUpdatedAt(),
                category.getDeletedAt());
    }
}
