import { useState } from "react";
import { Button, Card, DatePicker, Form, Input, Select, message } from "antd";
import { useNavigate } from "react-router-dom";
import dayjs from "dayjs";
import * as tripApi from "../../api/tripApi";
import { extractErrorMessage } from "../../utils/errorMessage";

const { RangePicker } = DatePicker;

const CURRENCIES = ["VND", "USD", "EUR", "THB", "JPY", "KRW", "SGD"];

/**
 * Trip creation screen — route `/trips/new`, linked from `TripListPage`'s "Tạo chuyến đi"
 * button. Name + date range + default currency; the current user is added as the first member
 * server-side automatically. On success, navigates straight to the new trip's `TripDetailPage`.
 */
export default function CreateTripPage() {
  const navigate = useNavigate();
  const [submitting, setSubmitting] = useState(false);

  async function handleFinish(values) {
    setSubmitting(true);
    try {
      const trip = await tripApi.createTrip({
        name: values.name,
        startDate: values.dateRange[0].format("YYYY-MM-DD"),
        endDate: values.dateRange[1].format("YYYY-MM-DD"),
        defaultCurrency: values.defaultCurrency,
      });
      message.success("Đã tạo chuyến đi");
      navigate(`/trips/${trip.id}`, { replace: true });
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể tạo chuyến đi"));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Card title="Tạo chuyến đi mới" style={{ maxWidth: 480 }}>
      <Form
        layout="vertical"
        onFinish={handleFinish}
        initialValues={{ defaultCurrency: "VND", dateRange: [dayjs(), dayjs().add(3, "day")] }}
      >
        <Form.Item
          label="Tên chuyến đi"
          name="name"
          rules={[{ required: true, message: "Vui lòng nhập tên chuyến đi" }]}
        >
          <Input placeholder="VD: Du lịch Đà Lạt" />
        </Form.Item>
        <Form.Item
          label="Thời gian"
          name="dateRange"
          rules={[{ required: true, message: "Vui lòng chọn khoảng thời gian" }]}
        >
          <RangePicker style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item
          label="Đơn vị tiền tệ mặc định"
          name="defaultCurrency"
          rules={[{ required: true, message: "Vui lòng chọn đơn vị tiền tệ" }]}
        >
          <Select options={CURRENCIES.map((c) => ({ value: c, label: c }))} />
        </Form.Item>
        <Form.Item>
          <Button type="primary" htmlType="submit" loading={submitting}>
            Tạo chuyến đi
          </Button>
        </Form.Item>
      </Form>
    </Card>
  );
}
