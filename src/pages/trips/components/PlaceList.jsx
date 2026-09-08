import { Empty, List, Tag, Typography } from "antd";
import { formatDateTime } from "../../../utils/dateFormatter";

/**
 * Read-only list of a trip's places — the "Địa điểm" tab's main content in `TripDetailPage`,
 * below `PlaceForm` and `PlaceFilterBar`. Each row's name links out to the place's Google Maps
 * URL (`target="_blank" rel="noopener noreferrer"`, per web-app/CLAUDE.md §5 — no embedded
 * map/iframe) and shows whether it was added manually or created inline from an expense.
 * @param {object} props
 * @param {Array<{id, name, note?, googleMapsUrl, createdFrom: "MANUAL"|"EXPENSE", createdAt}>} props.places
 */
export default function PlaceList({ places }) {
  if (places.length === 0) {
    return <Empty description="Chưa có địa điểm nào" />;
  }

  return (
    <List
      itemLayout="horizontal"
      dataSource={places}
      renderItem={(place) => (
        <List.Item>
          <List.Item.Meta
            title={
              <Typography.Link href={place.googleMapsUrl} target="_blank" rel="noopener noreferrer">
                {place.name}
              </Typography.Link>
            }
            description={
              <>
                {place.note && <div>{place.note}</div>}
                <div>
                  <Tag>{place.createdFrom === "EXPENSE" ? "Từ khoản chi" : "Thủ công"}</Tag>
                  {formatDateTime(place.createdAt)}
                </div>
              </>
            }
          />
        </List.Item>
      )}
    />
  );
}
