import { useCallback, useEffect, useRef, useState } from "react";
import * as expenseApi from "../api/expenseApi";
import type { Expense, ExpenseCategory } from "../api/expenseApi";

/**
 * Loads and re-loads the expense list of one trip for `ExpenseListScreen`, refetching whenever
 * `tripId` or `filter` (category/date range, from `ExpenseFilterBar`) changes, and exposes
 * `reload` for `navigation.addListener("focus", reload)` so returning from `ExpenseForm` shows the
 * newly-added expense without waiting for a filter change.
 *
 * @param tripId Trip whose expenses to load.
 * @param filter Category/date-range filter forwarded to `expenseApi.listExpenses`; only its
 *   primitive fields are compared between renders, so a fresh object literal each render is fine.
 * @returns `expenses`, `loading`, `error` (user-facing message or null), and `reload`.
 */
export function useExpenses(
  tripId: number,
  filter: { category?: ExpenseCategory; fromDate?: string; toDate?: string } = {}
) {
  const [expenses, setExpenses] = useState<Expense[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  // Same stale-response guard as useTrips — see there for why: a fast filter change (e.g. tapping
  // through categories) can otherwise let an older request's result land after a newer one's.
  const latestRequestIdRef = useRef(0);

  const reload = useCallback(async () => {
    const requestId = ++latestRequestIdRef.current;
    setLoading(true);
    setError(null);
    try {
      const data = await expenseApi.listExpenses(tripId, filter);
      if (latestRequestIdRef.current === requestId) {
        setExpenses(data);
      }
    } catch {
      if (latestRequestIdRef.current === requestId) {
        setError("Không thể tải danh sách chi tiêu");
      }
    } finally {
      if (latestRequestIdRef.current === requestId) {
        setLoading(false);
      }
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tripId, filter.category, filter.fromDate, filter.toDate]);

  useEffect(() => {
    reload();
  }, [reload]);

  return { expenses, loading, error, reload };
}
