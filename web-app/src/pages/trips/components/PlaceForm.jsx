import { useState } from "react";
import { Button, Form, Input, message } from "antd";
import * as placeApi from "../../../api/placeApi";
import { extractErrorMessage } from "../../../utils/errorMessage";

/**
 * Manual place-creation form — the top of the "Địa điểm" tab in `TripDetailPage` (as opposed to
 * creating a place inline from `ExpenseForm`). Name + required Google Maps URL + optional note.
 * @param {object} props
 * @param {string|number} props.tripId
 * @param {() => void} [props.onCreated] - called after a successful submit (form is reset
 *   first), so the parent can re-fetch the place list (`TripDetailPage.loadPlaces`).
 */
export default function PlaceForm({ tripId, onCreated }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);

  async function handleFinish(values) {
    setSubmitting(true);
    try {
      await placeApi.createPlace(tripId, values);
      message.success("Đã thêm địa điểm");
      form.resetFields();
      onCreated?.();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể thêm địa điểm"));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Form form={form} layout="vertical" onFinish={handleFinish}>
      <Form.Item label="Tên địa điểm" name="name" rules={[{ required: true, message: "Vui lòng nhập tên địa điểm" }]}>
        <Input />
      </Form.Item>
      <Form.Item
        label="URL Google Maps"
        name="googleMapsUrl"
        rules={[{ required: true, message: "Vui lòng nhập URL Google Maps" }]}
      >
        <Input placeholder="https://maps.google.com/..." />
      </Form.Item>
      <Form.Item label="Ghi chú (tùy chọn)" name="note">
        <Input.TextArea rows={2} />
      </Form.Item>
      <Form.Item>
        <Button type="primary" htmlType="submit" loading={submitting}>
          Thêm địa điểm
        </Button>
      </Form.Item>
    </Form>
  );
}
