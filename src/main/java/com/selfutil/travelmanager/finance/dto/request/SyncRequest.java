package com.selfutil.travelmanager.finance.dto.request;

import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One round-trip of the offline sync protocol: the client pushes everything it changed while
 * offline and asks for everything the server has seen since its last successful sync.
 *
 * The pushed items carry their full state (not a diff) plus `updatedAt` and `deletedAt`, which is
 * what makes the merge idempotent — re-sending the same batch after a dropped connection can
 * never corrupt anything, it just re-applies the same values.
 */
public record SyncRequest(
        /** Null on a first-ever sync, meaning "send me everything". */
        Instant lastSyncedAt,

        @NotNull List<CategoryChange> categories,
        @NotNull List<TransactionChange> transactions) {

    public record CategoryChange(
            @NotNull UUID id,
            String name,
            TransactionKind kind,
            String icon,
            @NotNull Instant updatedAt,
            /** Non-null means the client deleted it offline. */
            Instant deletedAt) {
    }

    public record TransactionChange(
            @NotNull UUID id,
            TransactionKind kind,
            BigDecimal amount,
            String currency,
            UUID categoryId,
            Instant occurredAt,
            String note,
            @NotNull Instant updatedAt,
            Instant deletedAt) {
    }
}
