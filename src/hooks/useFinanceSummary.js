import { useCallback, useEffect, useState } from "react";
import { message } from "antd";
import * as financeApi from "../api/financeApi";
import { extractErrorMessage } from "../utils/errorMessage";

// Calls finance-service's /summary directly rather than re-deriving totals client-side from the
// transaction list: unlike mobile-app (which computes locally so it still works offline),
// web-app is online-only, so reusing the server's already-correct aggregation avoids maintaining
// the same rounding/currency-grouping logic twice.
export function useFinanceSummary({ from, to } = {}) {
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(true);

  const reload = useCallback(async () => {
    setLoading(true);
    try {
      setSummary(await financeApi.getSummary({ from, to }));
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể tải thống kê"));
    } finally {
      setLoading(false);
    }
  }, [from, to]);

  useEffect(() => {
    reload();
  }, [reload]);

  return { summary, loading, reload };
}
