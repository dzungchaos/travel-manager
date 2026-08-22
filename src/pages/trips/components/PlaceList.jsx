import { Empty, List, Tag, Typography } from "antd";
import { formatDateTime } from "../../../utils/dateFormatter";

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
                <div style={{ color: "#999" }}>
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
