import { useCallback, useEffect, useState } from "react";
import * as expenseApi from "../api/expenseApi";
import type { Expense, ExpenseCategory } from "../api/expenseApi";

export function useExpenses(
  tripId: number,
  filter: { category?: ExpenseCategory; fromDate?: string; toDate?: string } = {}
) {
  const [expenses, setExpenses] = useState<Expense[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const reload = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setExpenses(await expenseApi.listExpenses(tripId, filter));
    } catch {
      setError("Không thể tải danh sách chi tiêu");
    } finally {
      setLoading(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tripId, filter.category, filter.fromDate, filter.toDate]);

  useEffect(() => {
    reload();
  }, [reload]);

  return { expenses, loading, error, reload };
}
