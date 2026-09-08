import { useState } from "react";
import { Button, Card, Form, Input, Typography, message } from "antd";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../../hooks/useAuth";
import { extractErrorMessage } from "../../utils/errorMessage";
import Logo from "../../components/common/Logo";

/**
 * Login screen — public route `/login`. Phone number + password only (no OTP, per
 * docs/CLAUDE.md §5). On success, redirects to the location the user was originally trying to
 * reach (`location.state.from`, set by `ProtectedRoute`) or `/trips` by default.
 * @see {@link AuthContext#login} for what the submit calls.
 */
export default function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [submitting, setSubmitting] = useState(false);

  async function handleFinish(values) {
    setSubmitting(true);
    try {
      await login(values);
      const redirectTo = location.state?.from?.pathname ?? "/trips";
      navigate(redirectTo, { replace: true });
    } catch (error) {
      message.error(extractErrorMessage(error, "Số điện thoại hoặc mật khẩu không đúng"));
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
          Đăng nhập
        </Typography.Title>
        <Form layout="vertical" onFinish={handleFinish}>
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
            rules={[{ required: true, message: "Vui lòng nhập mật khẩu" }]}
          >
            <Input.Password autoComplete="current-password" />
          </Form.Item>
          <Form.Item>
            <Button type="primary" htmlType="submit" block loading={submitting}>
              Đăng nhập
            </Button>
          </Form.Item>
        </Form>
        <div style={{ display: "flex", justifyContent: "space-between" }}>
          <Link to="/register">Chưa có tài khoản?</Link>
          <Link to="/forgot-password">Quên mật khẩu?</Link>
        </div>
      </Card>
    </div>
  );
}
