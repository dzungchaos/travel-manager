import { Spin } from "antd";

/**
 * Centered full-width loading indicator, shown in place of page content while an initial fetch
 * is in flight (e.g. `TripListPage`, `TripDetailPage`, `FriendsPage`). Purely presentational —
 * no side effects, no data fetching of its own.
 * @param {object} [props]
 * @param {object} [props.style] - merged over the default centering/padding styles.
 */
export default function LoadingSpinner({ style }) {
  return (
    <div style={{ display: "flex", justifyContent: "center", padding: 32, ...style }}>
      <Spin size="large" />
    </div>
  );
}
