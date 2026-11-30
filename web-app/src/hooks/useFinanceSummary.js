import { useCallback, useEffect, useState } from "react";
import { message } from "antd";
import * as financeApi from "../api/financeApi";
import { extractErrorMessage } from "../utils/errorMessage";

// Calls finance-service's /summary directly rather than re-deriving totals client-side from the
// transaction list: unlike mobile-app (which computes locally so it still works offline),
// web-app is online-only, so reusing the server's already-correct aggregation avoids maintaining
// the same rounding/currency-grouping logic twice.
/**
 * Loads server-aggregated income/expense totals + category breakdown for a date range,
 * refetching whenever `from`/`to` changes. Used by `FinancePage` to back the totals row and the
 * "Thống kê" tab's `CategoryBreakdownChart` — recomputed each time the selected month changes.
 *
 * Cleanup: the mount/dependency-change fetch is tied to an `AbortController` that aborts on
 * unmount or before the next fetch starts, so a stale response (e.g. from a month the user has
 * already navigated away from) can't overwrite the summary for the currently-selected month.
 * @param {{from?: string, to?: string}} [range]
 * @returns {{summary: object|null, loading: boolean, reload: () => Promise<void>}}
 */
export function useFinanceSummary({ from, to } = {}) {
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(true);

  const reload = useCallback(
    (signal) => {
      setLoading(true);
      return financeApi
        .getSummary({ from, to }, { signal })
        .then((data) => {
          if (!signal?.aborted) setSummary(data);
        })
        .catch((error) => {
          if (signal?.aborted) return;
          message.error(extractErrorMessage(error, "Không thể tải thống kê"));
        })
        .finally(() => {
          if (!signal?.aborted) setLoading(false);
        });
    },
    [from, to]
  );

  useEffect(() => {
    const controller = new AbortController();
    reload(controller.signal);
    return () => controller.abort();
  }, [reload]);

  return { summary, loading, reload };
}
