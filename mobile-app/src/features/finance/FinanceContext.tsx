import React, {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { AppState, type AppStateStatus } from "react-native";
import NetInfo from "@react-native-community/netinfo";
import * as store from "./storage/financeLocalStore";
import { clearFinanceDatabase } from "./storage/financeDatabase";
import { syncNow } from "./sync/financeSyncService";
import { newTransaction, updatedTransaction } from "./financeFactories";
import { useAuth } from "../../hooks/useAuth";
import type { FinanceCategory, FinanceTransaction, TransactionFilter } from "./types";

interface FinanceContextValue {
  /** Non-deleted categories currently in local SQLite (all, unfiltered). */
  categories: FinanceCategory[];
  /** Transactions matching the last filter passed to `reload` (or all, before any filter is set). */
  transactions: FinanceTransaction[];
  /** True until the first local-storage read completes — instant in practice, no network wait. */
  isLoading: boolean;
  /** Null while connectivity is still unknown (first render before NetInfo reports). */
  isOnline: boolean | null;
  /** True while a sync round-trip is in flight. */
  isSyncing: boolean;
  /** Count of local rows (categories + transactions) not yet confirmed synced. */
  pendingCount: number;
  /** Message from the most recent failed sync, or null. Never blocks the UI — local data stays
   * authoritative regardless, this is purely informational (see `SyncStatusBar`). */
  lastSyncError: string | null;

  /** Re-reads categories/transactions/pendingCount from local SQLite. Pass `filter` to change (and
   * remember) which transactions the screen wants — omit to re-read with the last-used filter,
   * e.g. after a sync completes. */
  reload: (filter?: TransactionFilter) => Promise<void>;
  /** Writes a new transaction to local SQLite (via `financeFactories.newTransaction`), reloads, and
   * kicks off a background sync. Resolves once the local write lands — never waits on the network. */
  createTransaction: (input: Parameters<typeof newTransaction>[0]) => Promise<void>;
  /** Same as {@link createTransaction} but updates an existing row in place (identity preserved,
   * so it doesn't become a new row server-side either). No-ops if `id` isn't found locally. */
  editTransaction: (id: string, input: Parameters<typeof newTransaction>[0]) => Promise<void>;
  /** Soft-deletes a transaction locally, reloads, and syncs. Soft delete (not a hard `DELETE`) so
   * the tombstone can be replayed to other devices during sync. */
  removeTransaction: (id: string) => Promise<void>;
  /** Creates or updates a category (identity via `category.id` — callers pass a fresh object from
   * `financeFactories.newCategory` to create, or a mutated existing one to edit). */
  saveCategory: (category: FinanceCategory) => Promise<void>;
  /** Soft-deletes a category. Transactions already pointing at it keep their `categoryId` and still
   * display its old name in historical reports — see `financeSummary.ts`'s category-lookup fallback. */
  removeCategory: (id: string) => Promise<void>;
  /** Triggers a sync round-trip immediately (used by pull-to-refresh). A no-op while confirmed
   * offline; connectivity regained and app-foreground events already call this automatically. */
  requestSync: () => Promise<void>;
}

const FinanceContext = createContext<FinanceContextValue | null>(null);

/**
 * Owns all state and mutations for the offline-first personal-finance feature — the local SQLite
 * read/write surface, sync orchestration, and connectivity tracking. Mounted once in `App.tsx`,
 * inside `AuthProvider` (its sync calls need a valid access token) and outside the trips
 * navigator (finance is a separate bounded context — docs/ARCHITECTURE.md §16). Consume via
 * `useFinance()`; every finance screen (`TransactionListScreen`, `TransactionFormScreen`,
 * `StatisticsScreen`, `CategoryManagerScreen`) reads and writes exclusively through it, never
 * touching `storage/financeLocalStore.ts` or `sync/financeSyncService.ts` directly.
 *
 * **The offline-first contract:** every mutation ({@link FinanceContextValue.createTransaction}
 * etc.) writes to local SQLite first and resolves immediately — the network is never on the
 * critical path. `requestSync` (called automatically after every mutation, and on connectivity/
 * foreground events below) pushes pending rows and pulls remote changes in the background;
 * `isOnline`/`isSyncing`/`pendingCount`/`lastSyncError` exist purely to inform the UI
 * (`SyncStatusBar`), never to gate it.
 *
 * **When a sync fires:** after every local mutation, when `NetInfo` reports the connection
 * transitioning offline→online, when `AppState` returns to `"active"` (in case another device
 * synced while this one was backgrounded), and on manual pull-to-refresh
 * (`TransactionListScreen`'s `RefreshControl`).
 *
 * **Cleanup:** the `NetInfo`/`AppState` listeners below both return their unsubscribe function from
 * their effect, and an in-flight sync's `AbortController` is aborted on unmount — required because,
 * per mobile-app/CLAUDE.md §6.1, a provider lives for the app's whole lifetime, so a leaked
 * listener here never goes away on its own. `isMountedRef` additionally guards `setState` calls
 * after unmount for the same reason `AuthContext`/`ThemeContext` do.
 *
 * **Auth boundary:** this provider depends on `useAuth()` to detect logout and wipe local data
 * (`clearFinanceDatabase`) — never the other way around. `AuthContext`/`axiosClient` (core) must
 * never import from `src/features/**`; see mobile-app/CLAUDE.md §6.1 for why coupling it the other
 * way would tie every future feature into the logout path.
 */
export function FinanceProvider({ children }: { children: React.ReactNode }) {
  const { isAuthenticated } = useAuth();
  const [categories, setCategories] = useState<FinanceCategory[]>([]);
  const [transactions, setTransactions] = useState<FinanceTransaction[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isOnline, setIsOnline] = useState<boolean | null>(null);
  const [isSyncing, setIsSyncing] = useState(false);
  const [pendingCount, setPendingCount] = useState(0);
  const [lastSyncError, setLastSyncError] = useState<string | null>(null);

  const isMountedRef = useRef(true);
  /** Remembers the filter the list screen last used, so a post-sync refresh keeps it applied. */
  const filterRef = useRef<TransactionFilter>({});
  /** Aborts an in-flight sync when the provider unmounts (e.g. on logout). */
  const syncAbortRef = useRef<AbortController | null>(null);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
      syncAbortRef.current?.abort();
    };
  }, []);

  const reload = useCallback(async (filter?: TransactionFilter) => {
    if (filter) {
      filterRef.current = filter;
    }
    const [nextCategories, nextTransactions, pending] = await Promise.all([
      store.listCategories(),
      store.listTransactions(filterRef.current),
      store.countPendingChanges(),
    ]);
    if (!isMountedRef.current) {
      return;
    }
    setCategories(nextCategories);
    setTransactions(nextTransactions);
    setPendingCount(pending);
    setIsLoading(false);
  }, []);

  const requestSync = useCallback(async () => {
    // Pointless (and slow, thanks to request timeouts) to attempt a sync while offline; the
    // connectivity listener below will trigger one the moment the connection returns.
    if (isOnline === false) {
      return;
    }

    syncAbortRef.current?.abort();
    const controller = new AbortController();
    syncAbortRef.current = controller;

    if (isMountedRef.current) {
      setIsSyncing(true);
      setLastSyncError(null);
    }
    try {
      await syncNow(controller.signal);
      await reload();
    } catch (error) {
      if (isMountedRef.current && !controller.signal.aborted) {
        // Sync failures are expected (flaky connection, server down) and never block the user —
        // local data stays authoritative and the pending rows go out on the next attempt.
        setLastSyncError(error instanceof Error ? error.message : "Đồng bộ thất bại");
      }
    } finally {
      if (isMountedRef.current) {
        setIsSyncing(false);
      }
    }
  }, [isOnline, reload]);

  // Initial load from local storage — instant, no network involved.
  useEffect(() => {
    void reload();
  }, [reload]);

  // Wipe local data when the session ends. This feature watches auth rather than AuthContext
  // calling into it: auth is a core concern and must not depend on a feature module, or every
  // feature added later would end up wired into the logout path (and, as it happened here, drag
  // its native dependencies into auth's unit tests).
  const wasAuthenticatedRef = useRef(isAuthenticated);
  useEffect(() => {
    const signedOut = wasAuthenticatedRef.current && !isAuthenticated;
    wasAuthenticatedRef.current = isAuthenticated;
    if (!signedOut) {
      return;
    }
    void clearFinanceDatabase()
      .then(() => reload())
      .catch(() => {
        // Best-effort: failing to clear must never block the user from logging out.
      });
  }, [isAuthenticated, reload]);

  // Sync when connectivity is regained. NetInfo returns an unsubscribe function; not calling it
  // on unmount would leave the listener (and this provider's state) alive for the app's lifetime.
  useEffect(() => {
    const unsubscribe = NetInfo.addEventListener((state) => {
      const online = Boolean(state.isConnected && state.isInternetReachable !== false);
      setIsOnline((previous) => {
        if (previous === false && online) {
          // Transition offline -> online: flush whatever accumulated while disconnected.
          void requestSync();
        }
        return online;
      });
    });
    return unsubscribe;
  }, [requestSync]);

  // Also sync when the app comes back to the foreground: another device may have added entries
  // while this one sat in the background, where NetInfo events don't necessarily fire.
  useEffect(() => {
    const subscription = AppState.addEventListener("change", (status: AppStateStatus) => {
      if (status === "active") {
        void requestSync();
      }
    });
    return () => subscription.remove();
  }, [requestSync]);

  const createTransaction = useCallback(
    async (input: Parameters<typeof newTransaction>[0]) => {
      await store.saveTransaction(newTransaction(input));
      await reload();
      void requestSync();
    },
    [reload, requestSync]
  );

  const editTransaction = useCallback(
    async (id: string, input: Parameters<typeof newTransaction>[0]) => {
      const existing = await store.getTransaction(id);
      if (!existing) {
        return;
      }
      await store.saveTransaction(updatedTransaction(existing, input));
      await reload();
      void requestSync();
    },
    [reload, requestSync]
  );

  const removeTransaction = useCallback(
    async (id: string) => {
      await store.softDeleteTransaction(id, new Date().toISOString());
      await reload();
      void requestSync();
    },
    [reload, requestSync]
  );

  const saveCategory = useCallback(
    async (category: FinanceCategory) => {
      await store.saveCategory({ ...category, pendingSync: true, clientUpdatedAt: new Date().toISOString() });
      await reload();
      void requestSync();
    },
    [reload, requestSync]
  );

  const removeCategory = useCallback(
    async (id: string) => {
      await store.softDeleteCategory(id, new Date().toISOString());
      await reload();
      void requestSync();
    },
    [reload, requestSync]
  );

  const value = useMemo<FinanceContextValue>(
    () => ({
      categories,
      transactions,
      isLoading,
      isOnline,
      isSyncing,
      pendingCount,
      lastSyncError,
      reload,
      createTransaction,
      editTransaction,
      removeTransaction,
      saveCategory,
      removeCategory,
      requestSync,
    }),
    [
      categories,
      transactions,
      isLoading,
      isOnline,
      isSyncing,
      pendingCount,
      lastSyncError,
      reload,
      createTransaction,
      editTransaction,
      removeTransaction,
      saveCategory,
      removeCategory,
      requestSync,
    ]
  );

  return <FinanceContext.Provider value={value}>{children}</FinanceContext.Provider>;
}

/** Reads {@link FinanceContext}; throws if called outside a `FinanceProvider`. */
export function useFinance(): FinanceContextValue {
  const context = useContext(FinanceContext);
  if (!context) {
    throw new Error("useFinance must be used within a FinanceProvider");
  }
  return context;
}
