import { useState } from "react";
import { Button, Form, Input, message } from "antd";
import * as placeApi from "../../../api/placeApi";
import { extractErrorMessage } from "../../../utils/errorMessage";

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
