package com.selfutil.travelmanager.finance.dto.request;

import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * DTO layer: request body for {@code POST /api/v1/finance/sync} — one round-trip of the offline
 * sync protocol. The client pushes everything it changed while offline and asks for everything
 * the server has seen since its last successful sync.
 *
 * <p>The pushed items carry their full current state (not a diff) plus {@code updatedAt} (the
 * device's edit time — despite the name, this is compared as {@code clientUpdatedAt} server-side;
 * see {@link com.selfutil.travelmanager.finance.entity.SyncableEntity} for why the server's own
 * {@code updatedAt} must never come from the client) and {@code deletedAt}. Carrying full state
 * rather than a diff is what makes the merge idempotent — re-sending the same batch after a
 * dropped connection can never corrupt anything, it just re-applies the same values.
 *
 * @param lastSyncedAt the watermark from the device's last successful sync (the {@code syncedAt}
 *                      that response returned), used to select which server-side changes to pull
 *                      back. {@code null} on a device's first-ever sync, meaning "send me
 *                      everything".
 * @param categories    every category the device created, edited, or soft-deleted since {@code
 *                      lastSyncedAt}, in no particular order.
 * @param transactions  every transaction the device created, edited, or soft-deleted since {@code
 *                      lastSyncedAt}, in no particular order.
 */
public record SyncRequest(
        Instant lastSyncedAt,

        @NotNull List<CategoryChange> categories,
        @NotNull List<TransactionChange> transactions) {

    /**
     * One pushed category create/edit/delete.
     *
     * @param id        client-generated category id; identifies the row whether it is new or
     *                  already exists on the server.
     * @param name      current display name. Ignored by the merge when this change loses the
     *                  last-write-wins comparison (see {@code SyncService#merge}), so it may be
     *                  stale/irrelevant in that case.
     * @param kind      current income/expense kind.
     * @param icon      current icon identifier, or {@code null}.
     * @param updatedAt device-clock instant of this edit (compared server-side as {@code
     *                  clientUpdatedAt}); required. This is the value the merge algorithm compares
     *                  against the stored row's own edit time to decide whether this push wins.
     * @param deletedAt non-null if the client deleted this category offline; propagated verbatim
     *                  to the server row so the deletion replays to the user's other devices.
     */
    public record CategoryChange(
            @NotNull UUID id,
            String name,
            TransactionKind kind,
            String icon,
            @NotNull Instant updatedAt,
            Instant deletedAt) {
    }

    /**
     * One pushed transaction create/edit/delete.
     *
     * @param id         client-generated transaction id; identifies the row whether it is new or
     *                   already exists on the server.
     * @param kind       current income/expense kind.
     * @param amount     current amount.
     * @param currency   current currency code.
     * @param categoryId current category id, or {@code null} for uncategorised. If it does not
     *                   resolve to a live category owned by this user whose kind matches {@code
     *                   kind}, the server silently downgrades it to {@code null} rather than
     *                   rejecting the whole batch (see {@code SyncService#resolveCategoryId}).
     * @param occurredAt current "when the money moved" value.
     * @param note       current free-text note, or {@code null}.
     * @param updatedAt  device-clock instant of this edit (compared server-side as {@code
     *                   clientUpdatedAt}); required.
     * @param deletedAt  non-null if the client deleted this transaction offline; propagated
     *                   verbatim to the server row so the deletion replays to the user's other
     *                   devices.
     */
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
