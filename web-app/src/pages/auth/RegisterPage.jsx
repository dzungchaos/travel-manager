import { useState } from "react";
import { Button, Card, Form, Input, Typography, message } from "antd";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../../hooks/useAuth";
import { extractErrorMessage } from "../../utils/errorMessage";
import Logo from "../../components/common/Logo";

/**
 * Registration screen — public route `/register`. Phone number + password + display name; on
 * success the user is auto-logged-in (`AuthContext.register` stores the token and profile) and
 * redirected straight to `/trips`, no separate login step.
 */
export default function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [submitting, setSubmitting] = useState(false);

  async function handleFinish(values) {
    setSubmitting(true);
    try {
      await register(values);
      navigate("/trips", { replace: true });
    } catch (error) {
      message.error(extractErrorMessage(error, "Đăng ký thất bại"));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div style={{ display: "flex", justifyContent: "center", alignItems: "center", minHeight: "100vh", padding: 16 }}>
      <Card style={{ width: 360 }}>
        <div style={{ display: "flex", justifyContent: "center", marginBottom: 8 }}>
          <Logo size={64} />
        </div>
        <Typography.Title level={3} style={{ textAlign: "center" }}>
          Đăng ký
        </Typography.Title>
        <Form layout="vertical" onFinish={handleFinish}>
          <Form.Item
            label="Tên hiển thị"
            name="displayName"
            rules={[{ required: true, message: "Vui lòng nhập tên hiển thị" }]}
          >
            <Input autoComplete="name" />
          </Form.Item>
          <Form.Item
            label="Số điện thoại"
            name="phoneNumber"
            rules={[{ required: true, message: "Vui lòng nhập số điện thoại" }]}
          >
            <Input autoComplete="tel" />
          </Form.Item>
          <Form.Item
            label="Mật khẩu"
            name="password"
            rules={[
              { required: true, message: "Vui lòng nhập mật khẩu" },
              { min: 6, message: "Mật khẩu tối thiểu 6 ký tự" },
            ]}
          >
            <Input.Password autoComplete="new-password" />
          </Form.Item>
          <Form.Item>
            <Button type="primary" htmlType="submit" block loading={submitting}>
              Đăng ký
            </Button>
          </Form.Item>
        </Form>
        <div style={{ textAlign: "center" }}>
          <Link to="/login">Đã có tài khoản? Đăng nhập</Link>
        </div>
      </Card>
    </div>
  );
}
