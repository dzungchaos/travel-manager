package com.selfutil.travelmanager.finance.dto.response;

import com.selfutil.travelmanager.finance.entity.Category;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;

import java.time.Instant;
import java.util.UUID;

/** `deletedAt` is part of the contract because sync responses reuse this shape to tell a client
 * that a category it still has locally was deleted elsewhere. */
public record CategoryResponse(
        UUID id,
        String name,
        TransactionKind kind,
        String icon,
        Instant updatedAt,
        Instant deletedAt) {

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
