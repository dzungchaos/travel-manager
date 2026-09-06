package com.selfutil.travelmanager.finance.dto.response;

import java.time.Instant;
import java.util.List;

/**
 * The server's half of a sync round-trip.
 *
 * `syncedAt` is the server's clock, and the client must store it verbatim and send it back as
 * `lastSyncedAt` next time — deriving that watermark from the device clock instead would silently
 * skip or re-fetch rows whenever the phone's time drifts from the server's.
 */
public record SyncResponse(
        Instant syncedAt,
        List<CategoryResponse> categories,
        List<TransactionResponse> transactions) {
}
