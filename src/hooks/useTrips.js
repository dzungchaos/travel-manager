import { useCallback, useEffect, useState } from "react";
import { message } from "antd";
import * as tripApi from "../api/tripApi";
import { extractErrorMessage } from "../utils/errorMessage";

export function useTrips({ name, dateRange } = { dateRange: [undefined, undefined] }) {
  const [trips, setTrips] = useState([]);
  const [loading, setLoading] = useState(true);

  const reload = useCallback(async () => {
    setLoading(true);
    try {
      const data = await tripApi.listTrips({ name, startDate: dateRange[0], endDate: dateRange[1] });
      setTrips(data);
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể tải danh sách chuyến đi"));
    } finally {
      setLoading(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [name, dateRange[0], dateRange[1]]);

  useEffect(() => {
    reload();
  }, [reload]);

  return { trips, loading, reload };
}
