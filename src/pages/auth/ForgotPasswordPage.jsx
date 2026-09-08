import { useState } from "react";
import { Button, Card, Form, Input, Result, Typography, message } from "antd";
import { Link } from "react-router-dom";
import * as authApi from "../../api/authApi";
import { extractErrorMessage } from "../../utils/errorMessage";
import Logo from "../../components/common/Logo";

/**
 * "Quên mật khẩu" screen — public route `/forgot-password`. Deliberately just a phone-number
 * form + a confirmation screen — there is no OTP/reset-link step in this app; submitting notifies
 * the admin via Telegram, who resets the password out-of-band and relays it to the user manually
 * (docs/ARCHITECTURE.md §5). The UI never learns whether the phone number exists, matching the
 * backend's 202-regardless-of-existence response.
 */
export default function ForgotPasswordPage() {
  const [submitting, setSubmitting] = useState(false);
  const [submitted, setSubmitted] = useState(false);

  async function handleFinish({ phoneNumber }) {
    setSubmitting(true);
    try {
      await authApi.forgotPassword(phoneNumber);
      setSubmitted(true);
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể gửi yêu cầu, vui lòng thử lại"));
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
        {submitted ? (
          <Result
            status="success"
            title="Yêu cầu đã được gửi"
            subTitle="Vui lòng chờ admin liên hệ lại để cấp mật khẩu mới cho bạn."
            extra={<Link to="/login">Về trang đăng nhập</Link>}
          />
        ) : (
          <>
            <Typography.Title level={3} style={{ textAlign: "center" }}>
              Quên mật khẩu
            </Typography.Title>
            <Typography.Paragraph type="secondary">
              Nhập số điện thoại của bạn. Admin sẽ được thông báo và liên hệ lại để đặt mật khẩu mới.
            </Typography.Paragraph>
            <Form layout="vertical" onFinish={handleFinish}>
              <Form.Item
                label="Số điện thoại"
                name="phoneNumber"
                rules={[{ required: true, message: "Vui lòng nhập số điện thoại" }]}
              >
                <Input autoComplete="tel" />
              </Form.Item>
              <Form.Item>
                <Button type="primary" htmlType="submit" block loading={submitting}>
                  Gửi yêu cầu
                </Button>
              </Form.Item>
            </Form>
            <div style={{ textAlign: "center" }}>
              <Link to="/login">Quay lại đăng nhập</Link>
            </div>
          </>
        )}
      </Card>
    </div>
  );
}
