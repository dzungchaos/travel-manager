import { useEffect } from "react";
import { Button, Card, Form, Input, Typography, message } from "antd";
import { Link } from "react-router-dom";
import { useAuth } from "../../hooks/useAuth";
import * as userApi from "../../api/userApi";
import { extractErrorMessage } from "../../utils/errorMessage";

/**
 * Own-profile screen — route `/profile`. Shows the read-only phone number, an editable
 * display-name/avatar-URL form, and a link to `ChangePasswordPage`. On save, calls
 * `userApi.updateMyProfile` then `AuthContext.refreshProfile()` so `Header`'s avatar/name
 * re-render immediately with the new values.
 */
export default function ProfilePage() {
  const { user, refreshProfile } = useAuth();
  const [form] = Form.useForm();

  // Syncs the form's fields whenever the AuthContext user changes (e.g. after refreshProfile()
  // below resolves) — no fetch of its own, this component reads the profile AuthContext already
  // has rather than re-fetching it.
  useEffect(() => {
    if (user) {
      form.setFieldsValue({ displayName: user.displayName, avatarUrl: user.avatarUrl });
    }
  }, [user, form]);

  async function handleFinish(values) {
    try {
      await userApi.updateMyProfile(values);
      await refreshProfile();
      message.success("Đã cập nhật hồ sơ");
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể cập nhật hồ sơ"));
    }
  }

  return (
    <Card title="Hồ sơ cá nhân" style={{ maxWidth: 480 }}>
      <Typography.Paragraph type="secondary">Số điện thoại: {user?.phoneNumber}</Typography.Paragraph>
      <Form form={form} layout="vertical" onFinish={handleFinish}>
        <Form.Item
          label="Tên hiển thị"
          name="displayName"
          rules={[{ required: true, message: "Vui lòng nhập tên hiển thị" }]}
        >
          <Input />
        </Form.Item>
        <Form.Item label="Ảnh đại diện (URL)" name="avatarUrl">
          <Input placeholder="https://..." />
        </Form.Item>
        <Form.Item>
          <Button type="primary" htmlType="submit">
            Lưu thay đổi
          </Button>
        </Form.Item>
      </Form>
      <Link to="/profile/password">Đổi mật khẩu</Link>
    </Card>
  );
}
