import { useCallback, useEffect, useState } from "react";
import { message } from "antd";
import * as expenseApi from "../api/expenseApi";
import { extractErrorMessage } from "../utils/errorMessage";

/**
 * Loads a trip's expense list, refetching whenever `tripId`, `category`, or `dateRange`
 * changes. Used by `TripDetailPage`'s "Chi tiêu" tab to back `ExpenseFilterBar` + `ExpenseList`.
 *
 * Cleanup: same `AbortController` pattern as `useTrips` — the mount/dependency-change fetch is
 * aborted on unmount or before the next fetch starts, so a stale response can't call
 * `setExpenses`/`setLoading` after the fact. The returned `reload()` is also called manually
 * (e.g. `handleExpenseCreated` in `TripDetailPage`) without that cancellation, since it's a
 * one-off tied to a user action.
 * @param {string|number} tripId
 * @param {{category?: string, dateRange?: [string|undefined, string|undefined]}} [filters]
 * @returns {{expenses: Array<object>, loading: boolean, reload: () => Promise<void>}}
 */
export function useExpenses(tripId, { category, dateRange } = { dateRange: [undefined, undefined] }) {
  const [expenses, setExpenses] = useState([]);
  const [loading, setLoading] = useState(true);

  const reload = useCallback(
    (signal) => {
      setLoading(true);
      return expenseApi
        .listExpenses(tripId, { category, fromDate: dateRange[0], toDate: dateRange[1] }, { signal })
        .then((data) => {
          if (!signal?.aborted) setExpenses(data);
        })
        .catch((error) => {
          if (signal?.aborted) return;
          message.error(extractErrorMessage(error, "Không thể tải danh sách chi tiêu"));
        })
        .finally(() => {
          if (!signal?.aborted) setLoading(false);
        });
      // eslint-disable-next-line react-hooks/exhaustive-deps
    },
    [tripId, category, dateRange[0], dateRange[1]]
  );

  useEffect(() => {
    const controller = new AbortController();
    reload(controller.signal);
    return () => controller.abort();
  }, [reload]);

  return { expenses, loading, reload };
}
