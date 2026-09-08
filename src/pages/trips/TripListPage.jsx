import { useState } from "react";
import { Button, Card, Empty, Input, List, Tag } from "antd";
import { PlusOutlined } from "@ant-design/icons";
import { useNavigate } from "react-router-dom";
import { useTrips } from "../../hooks/useTrips";
import DateRangePicker from "../../components/common/DateRangePicker";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import { formatDate } from "../../utils/dateFormatter";

/**
 * Trip list screen — route `/trips`, the default landing page after login. Search-by-name box +
 * date-range filter (both backed by `useTrips`), a list of trips (click to open
 * `TripDetailPage`), and a "Tạo chuyến đi" button linking to `CreateTripPage`.
 */
export default function TripListPage() {
  const navigate = useNavigate();
  const [name, setName] = useState("");
  const [dateRange, setDateRange] = useState([undefined, undefined]);
  const { trips, loading } = useTrips({ name, dateRange });

  return (
    <Card
      title="Chuyến đi"
      extra={
        <Button type="primary" icon={<PlusOutlined />} onClick={() => navigate("/trips/new")}>
          Tạo chuyến đi
        </Button>
      }
    >
      <div style={{ display: "flex", gap: 12, marginBottom: 16, flexWrap: "wrap" }}>
        <Input.Search
          placeholder="Tìm theo tên chuyến đi"
          allowClear
          onSearch={setName}
          style={{ maxWidth: 280 }}
        />
        <DateRangePicker value={dateRange} onChange={setDateRange} style={{ maxWidth: 280 }} />
      </div>

      {loading ? (
        <LoadingSpinner />
      ) : trips.length === 0 ? (
        <Empty description="Chưa có chuyến đi nào" />
      ) : (
        <List
          itemLayout="horizontal"
          dataSource={trips}
          renderItem={(trip) => (
            <List.Item onClick={() => navigate(`/trips/${trip.id}`)} style={{ cursor: "pointer" }}>
              <List.Item.Meta
                title={trip.name}
                description={`${formatDate(trip.startDate)} - ${formatDate(trip.endDate)} · ${trip.memberCount} thành viên`}
              />
              <Tag>{trip.defaultCurrency}</Tag>
            </List.Item>
          )}
        />
      )}
    </Card>
  );
}
