import { useState } from "react";
import { Button, Card, Form, Input, message } from "antd";
import { useNavigate } from "react-router-dom";
import * as userApi from "../../api/userApi";
import { extractErrorMessage } from "../../utils/errorMessage";

/**
 * "Đổi mật khẩu" screen — route `/profile/password`, linked from `ProfilePage`. Requires the
 * old password (this is the logged-in change-password flow, distinct from the OTP-less
 * admin-mediated `ForgotPasswordPage`). On success, navigates back to `/profile`.
 */
export default function ChangePasswordPage() {
  const navigate = useNavigate();
  const [submitting, setSubmitting] = useState(false);

  async function handleFinish({ oldPassword, newPassword }) {
    setSubmitting(true);
    try {
      await userApi.changePassword({ oldPassword, newPassword });
      message.success("Đã đổi mật khẩu");
      navigate("/profile");
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể đổi mật khẩu"));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Card title="Đổi mật khẩu" style={{ maxWidth: 420 }}>
      <Form layout="vertical" onFinish={handleFinish}>
        <Form.Item
          label="Mật khẩu cũ"
          name="oldPassword"
          rules={[{ required: true, message: "Vui lòng nhập mật khẩu cũ" }]}
        >
          <Input.Password autoComplete="current-password" />
        </Form.Item>
        <Form.Item
          label="Mật khẩu mới"
          name="newPassword"
          rules={[
            { required: true, message: "Vui lòng nhập mật khẩu mới" },
            { min: 6, message: "Mật khẩu tối thiểu 6 ký tự" },
          ]}
        >
          <Input.Password autoComplete="new-password" />
        </Form.Item>
        <Form.Item>
          <Button type="primary" htmlType="submit" loading={submitting}>
            Đổi mật khẩu
          </Button>
        </Form.Item>
      </Form>
    </Card>
  );
}
