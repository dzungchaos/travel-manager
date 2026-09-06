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
  categories: FinanceCategory[];
  transactions: FinanceTransaction[];
  isLoading: boolean;
  /** Null while connectivity is still unknown (first render before NetInfo reports). */
  isOnline: boolean | null;
  isSyncing: boolean;
  pendingCount: number;
  lastSyncError: string | null;

  reload: (filter?: TransactionFilter) => Promise<void>;
  createTransaction: (input: Parameters<typeof newTransaction>[0]) => Promise<void>;
  editTransaction: (id: string, input: Parameters<typeof newTransaction>[0]) => Promise<void>;
  removeTransaction: (id: string) => Promise<void>;
  saveCategory: (category: FinanceCategory) => Promise<void>;
  removeCategory: (id: string) => Promise<void>;
  requestSync: () => Promise<void>;
}

const FinanceContext = createContext<FinanceContextValue | null>(null);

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

export function useFinance(): FinanceContextValue {
  const context = useContext(FinanceContext);
  if (!context) {
    throw new Error("useFinance must be used within a FinanceProvider");
  }
  return context;
}
