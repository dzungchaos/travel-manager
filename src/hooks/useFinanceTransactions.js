import { useCallback, useEffect, useState } from "react";
import { message } from "antd";
import * as financeApi from "../api/financeApi";
import { extractErrorMessage } from "../utils/errorMessage";

/**
 * Loads the current user's personal-finance transactions, refetching whenever `from`/`to`
 * (selected month), `kind`, or `categoryId` changes. Used by `FinancePage`'s "Giao dịch" tab to
 * back `TransactionTable`.
 *
 * Cleanup: the mount/dependency-change fetch is tied to an `AbortController` that aborts on
 * unmount or before the next fetch starts, so a stale response (e.g. from a filter combination
 * the user has already changed away from) can't overwrite the currently-displayed list. The
 * returned `reload()` is also called manually after create/update/delete elsewhere in
 * `FinancePage` without that cancellation, since it's a one-off tied to a user action.
 * @param {{from?: string, to?: string, kind?: "INCOME"|"EXPENSE", categoryId?: string|number}} [filters]
 * @returns {{transactions: Array<object>, loading: boolean, reload: () => Promise<void>}}
 */
export function useFinanceTransactions({ from, to, kind, categoryId } = {}) {
  const [transactions, setTransactions] = useState([]);
  const [loading, setLoading] = useState(true);

  const reload = useCallback(
    (signal) => {
      setLoading(true);
      return financeApi
        .listTransactions({ from, to, kind, categoryId }, { signal })
        .then((data) => {
          if (!signal?.aborted) setTransactions(data);
        })
        .catch((error) => {
          if (signal?.aborted) return;
          message.error(extractErrorMessage(error, "Không thể tải danh sách giao dịch"));
        })
        .finally(() => {
          if (!signal?.aborted) setLoading(false);
        });
      // eslint-disable-next-line react-hooks/exhaustive-deps
    },
    [from, to, kind, categoryId]
  );

  useEffect(() => {
    const controller = new AbortController();
    reload(controller.signal);
    return () => controller.abort();
  }, [reload]);

  return { transactions, loading, reload };
}
