import { useCallback, useEffect, useState } from "react";
import * as tripApi from "../api/tripApi";
import type { Trip } from "../api/tripApi";

export function useTrips(filter: { name?: string; startDate?: string; endDate?: string } = {}) {
  const [trips, setTrips] = useState<Trip[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const reload = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setTrips(await tripApi.listTrips(filter));
    } catch {
      setError("Không thể tải danh sách chuyến đi");
    } finally {
      setLoading(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [filter.name, filter.startDate, filter.endDate]);

  useEffect(() => {
    reload();
  }, [reload]);

  return { trips, loading, error, reload };
}
