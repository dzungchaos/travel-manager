import { useCallback, useEffect, useState } from "react";
import { message } from "antd";
import * as expenseApi from "../api/expenseApi";
import { extractErrorMessage } from "../utils/errorMessage";

export function useExpenses(tripId, { category, dateRange } = { dateRange: [undefined, undefined] }) {
  const [expenses, setExpenses] = useState([]);
  const [loading, setLoading] = useState(true);

  const reload = useCallback(async () => {
    setLoading(true);
    try {
      const data = await expenseApi.listExpenses(tripId, {
        category,
        fromDate: dateRange[0],
        toDate: dateRange[1],
      });
      setExpenses(data);
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể tải danh sách chi tiêu"));
    } finally {
      setLoading(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tripId, category, dateRange[0], dateRange[1]]);

  useEffect(() => {
    reload();
  }, [reload]);

  return { expenses, loading, reload };
}
