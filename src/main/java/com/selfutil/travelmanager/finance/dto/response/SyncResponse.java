package com.selfutil.travelmanager.finance.dto.response;

import java.time.Instant;
import java.util.List;

/**
 * DTO layer: response shape for {@code POST /api/v1/finance/sync} — the server's half of a sync
 * round-trip: the new watermark plus everything the account has changed since the device's
 * previous watermark (including the server's resulting version of any row the device just pushed
 * but lost a last-write-wins conflict on).
 *
 * @param syncedAt     the server's clock at the moment this sync was processed (captured before
 *                      the pull queries ran — see {@code SyncService#sync}). The client must store
 *                      this verbatim and send it back as {@code SyncRequest.lastSyncedAt} next
 *                      time; deriving that watermark from the device clock instead would silently
 *                      skip or re-fetch rows whenever the phone's time drifts from the server's.
 * @param categories    every category changed (created, edited, or soft-deleted) since the
 *                      device's previous watermark, including ones just pushed by this same
 *                      request.
 * @param transactions  every transaction changed since the device's previous watermark, including
 *                      ones just pushed by this same request.
 */
public record SyncResponse(
        Instant syncedAt,
        List<CategoryResponse> categories,
        List<TransactionResponse> transactions) {
}
