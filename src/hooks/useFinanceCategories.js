import { useCallback, useEffect, useState } from "react";
import { message } from "antd";
import * as financeApi from "../api/financeApi";
import { extractErrorMessage } from "../utils/errorMessage";

/**
 * Loads the current user's personal-finance categories (both kinds). Used by `FinancePage` to
 * feed the transaction filter bar, the transaction form's category picker, and
 * `CategoryManagerDrawer`.
 *
 * Cleanup: the mount fetch is tied to an `AbortController` that aborts on unmount, so a slow
 * response can't call `setCategories`/`setLoading` after the component is gone. The returned
 * `reload()` is also called manually after create/update/delete in `CategoryManagerDrawer`
 * without that cancellation, since it's a one-off tied to a user action.
 * @returns {{categories: Array<object>, loading: boolean, reload: () => Promise<void>}}
 */
export function useFinanceCategories() {
  const [categories, setCategories] = useState([]);
  const [loading, setLoading] = useState(true);

  const reload = useCallback((signal) => {
    setLoading(true);
    return financeApi
      .listCategories({ signal })
      .then((data) => {
        if (!signal?.aborted) setCategories(data);
      })
      .catch((error) => {
        if (signal?.aborted) return;
        message.error(extractErrorMessage(error, "Không thể tải danh sách danh mục"));
      })
      .finally(() => {
        if (!signal?.aborted) setLoading(false);
      });
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    reload(controller.signal);
    return () => controller.abort();
  }, [reload]);

  return { categories, loading, reload };
}
