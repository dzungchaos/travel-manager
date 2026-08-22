import { useState } from "react";
import { Button, Form, Input, message } from "antd";
import * as tripApi from "../../../api/tripApi";
import { extractErrorMessage } from "../../../utils/errorMessage";

export default function TripNoteForm({ tripId, onCreated }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);

  async function handleFinish(values) {
    setSubmitting(true);
    try {
      await tripApi.createTripNote(tripId, values.content);
      message.success("Đã thêm ghi chú");
      form.resetFields();
      onCreated?.();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể thêm ghi chú"));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Form form={form} layout="vertical" onFinish={handleFinish}>
      <Form.Item
        label="Ghi chú"
        name="content"
        rules={[{ required: true, message: "Vui lòng nhập nội dung ghi chú" }]}
      >
        <Input.TextArea rows={2} placeholder="VD: link folder ảnh Google Photos, cảm nghĩ về chuyến đi..." />
      </Form.Item>
      <Form.Item>
        <Button type="primary" htmlType="submit" loading={submitting}>
          Thêm ghi chú
        </Button>
      </Form.Item>
    </Form>
  );
}
