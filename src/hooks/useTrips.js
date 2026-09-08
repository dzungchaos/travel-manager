import { useCallback, useEffect, useState } from "react";
import { message } from "antd";
import * as tripApi from "../api/tripApi";
import { extractErrorMessage } from "../utils/errorMessage";

/**
 * Loads the current user's trip list, refetching whenever `name` or `dateRange` changes. Used
 * by `TripListPage` to back its search box + date-range filter.
 *
 * Cleanup: the fetch triggered on mount/dependency-change is tied to an `AbortController` that
 * aborts on unmount or before the next fetch starts, so a slow response arriving after the
 * component has moved on never calls `setTrips`/`setLoading` (memory-leak guard — see
 * feedback_coding_principles.md). Calling the returned `reload()` manually (e.g. after creating
 * a trip elsewhere) does not carry this cancellation, since that call is a one-off tied to a
 * user action rather than a fetch racing the component's own lifecycle.
 * @param {{name?: string, dateRange?: [string|undefined, string|undefined]}} [filters]
 * @returns {{trips: Array<object>, loading: boolean, reload: () => Promise<void>}}
 */
export function useTrips({ name, dateRange } = { dateRange: [undefined, undefined] }) {
  const [trips, setTrips] = useState([]);
  const [loading, setLoading] = useState(true);

  const reload = useCallback(
    (signal) => {
      setLoading(true);
      return tripApi
        .listTrips({ name, startDate: dateRange[0], endDate: dateRange[1] }, { signal })
        .then((data) => {
          if (!signal?.aborted) setTrips(data);
        })
        .catch((error) => {
          if (signal?.aborted) return;
          message.error(extractErrorMessage(error, "Không thể tải danh sách chuyến đi"));
        })
        .finally(() => {
          if (!signal?.aborted) setLoading(false);
        });
      // eslint-disable-next-line react-hooks/exhaustive-deps
    },
    [name, dateRange[0], dateRange[1]]
  );

  useEffect(() => {
    const controller = new AbortController();
    reload(controller.signal);
    return () => controller.abort();
  }, [reload]);

  return { trips, loading, reload };
}
