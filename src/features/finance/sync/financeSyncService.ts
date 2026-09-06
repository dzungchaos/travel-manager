import * as financeApi from "../api/financeApi";
import {
  applySyncResult,
  getLastSyncedAt,
  listPendingChanges,
} from "../storage/financeLocalStore";

/**
 * Drives one sync round-trip and keeps concurrent callers from overlapping.
 *
 * Several things can ask for a sync at roughly the same moment — the connectivity listener firing
 * as Wi-Fi reconnects, the user pulling to refresh, the app returning to the foreground. Letting
 * two run at once would push the same pending rows twice and race on the watermark, so they all
 * funnel through one in-flight promise here (the same pattern axiosClient uses for token refresh).
 */

export type SyncStatus = "idle" | "syncing" | "error";

let inFlight: Promise<SyncOutcome> | null = null;

export interface SyncOutcome {
  syncedAt: string;
  pushed: number;
  pulled: number;
}

export async function syncNow(signal?: AbortSignal): Promise<SyncOutcome> {
  if (inFlight) {
    return inFlight;
  }

  inFlight = runSync(signal).finally(() => {
    inFlight = null;
  });
  return inFlight;
}

async function runSync(signal?: AbortSignal): Promise<SyncOutcome> {
  const [lastSyncedAt, pending] = await Promise.all([getLastSyncedAt(), listPendingChanges()]);

  const result = await financeApi.sync({
    lastSyncedAt,
    categories: pending.categories,
    transactions: pending.transactions,
    signal,
  });

  await applySyncResult({
    categories: result.categories,
    transactions: result.transactions,
    // Only the ids actually sent are cleared — see applySyncResult for why that matters when the
    // user keeps editing while the request is in flight.
    pushedCategoryIds: pending.categories.map((c) => c.id),
    pushedTransactionIds: pending.transactions.map((t) => t.id),
    syncedAt: result.syncedAt,
  });

  return {
    syncedAt: result.syncedAt,
    pushed: pending.categories.length + pending.transactions.length,
    pulled: result.categories.length + result.transactions.length,
  };
}

/** True while a sync is running — lets callers avoid queueing another one needlessly. */
export function isSyncing(): boolean {
  return inFlight !== null;
}
