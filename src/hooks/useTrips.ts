import { useCallback, useEffect, useRef, useState } from "react";
import * as tripApi from "../api/tripApi";
import type { Trip } from "../api/tripApi";

/**
 * Loads and re-loads the trip list for `TripListScreen`, refetching whenever `filter` (by name
 * and/or date range, from the screen's search box and `DateRangePicker`) changes.
 *
 * @param filter Search filter forwarded as-is to `tripApi.listTrips`; omitted fields mean "no
 *   constraint on that field". Only its `name`/`startDate`/`endDate` values are compared between
 *   renders (not object identity), so passing a fresh object literal every render is fine.
 * @returns `trips` (current page from the last successful load), `loading`, `error` (a
 *   user-facing message, or null), and `reload` to trigger a manual refetch (e.g. on pull-to-refresh
 *   or when a screen regains focus).
 */
export function useTrips(filter: { name?: string; startDate?: string; endDate?: string } = {}) {
  const [trips, setTrips] = useState<Trip[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  // Guards against a slow, stale request overwriting a newer one's result — e.g. the user types
  // in the search box faster than requests resolve, and an earlier keystroke's response arrives
  // after a later one's. Only the response matching the most recently *started* request is applied.
  const latestRequestIdRef = useRef(0);

  const reload = useCallback(async () => {
    const requestId = ++latestRequestIdRef.current;
    setLoading(true);
    setError(null);
    try {
      const data = await tripApi.listTrips(filter);
      if (latestRequestIdRef.current === requestId) {
        setTrips(data);
      }
    } catch {
      if (latestRequestIdRef.current === requestId) {
        setError("Không thể tải danh sách chuyến đi");
      }
    } finally {
      if (latestRequestIdRef.current === requestId) {
        setLoading(false);
      }
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [filter.name, filter.startDate, filter.endDate]);

  useEffect(() => {
    reload();
  }, [reload]);

  return { trips, loading, error, reload };
}
