import { useCallback, useEffect, useState } from "react";
import { message } from "antd";
import * as financeApi from "../api/financeApi";
import { extractErrorMessage } from "../utils/errorMessage";

export function useFinanceTransactions({ from, to, kind, categoryId } = {}) {
  const [transactions, setTransactions] = useState([]);
  const [loading, setLoading] = useState(true);

  const reload = useCallback(async () => {
    setLoading(true);
    try {
      setTransactions(await financeApi.listTransactions({ from, to, kind, categoryId }));
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể tải danh sách giao dịch"));
    } finally {
      setLoading(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [from, to, kind, categoryId]);

  useEffect(() => {
    reload();
  }, [reload]);

  return { transactions, loading, reload };
}
