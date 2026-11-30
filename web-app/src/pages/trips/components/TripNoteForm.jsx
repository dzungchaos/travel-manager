import { useState } from "react";
import { Button, Form, Input, message } from "antd";
import * as tripApi from "../../../api/tripApi";
import { extractErrorMessage } from "../../../utils/errorMessage";

/**
 * Trip-note creation form — the top of the "Ghi chú" tab in `TripDetailPage`. Free text (max
 * 2000 chars server-side), no structure — any trip member can add one (docs/CLAUDE.md §6.6).
 * @param {object} props
 * @param {string|number} props.tripId
 * @param {() => void} [props.onCreated] - called after a successful submit (form is reset
 *   first), so the parent can re-fetch the notes list (`TripDetailPage.loadNotes`).
 */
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
