import { Avatar, Button, Dropdown, Layout, Typography, theme } from "antd";
import { LogoutOutlined, MoonOutlined, SunOutlined, UserOutlined } from "@ant-design/icons";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../hooks/useAuth";
import { useThemeMode } from "../../context/ThemeContext";
import { BRAND_SURFACE_DARK, BRAND_SURFACE_LIGHT } from "../../theme/brandColors";
import Logo from "../common/Logo";

const { Header: AntHeader } = Layout;

/**
 * App header — rendered by `AppLayout` above `Sidebar`+content on every authenticated screen.
 * Shows the `Logo` + app name, a Night Mode toggle (sun/moon icon, calls `useThemeMode`'s
 * `toggleMode`), and a user dropdown (avatar + display name) with links to "Hồ sơ cá nhân" and
 * "Đăng xuất" (calls `useAuth`'s `logout()` then navigates to `/login`).
 *
 * No props. Reads `user` from `AuthContext` and `isDark` from `ThemeContext`.
 */
export default function Header() {
  const { user, logout } = useAuth();
  const { isDark, toggleMode } = useThemeMode();
  const navigate = useNavigate();
  const { token } = theme.useToken();

  const menuItems = [
    { key: "profile", icon: <UserOutlined />, label: "Hồ sơ cá nhân" },
    { key: "logout", icon: <LogoutOutlined />, label: "Đăng xuất" },
  ];

  function handleMenuClick({ key }) {
    if (key === "profile") {
      navigate("/profile");
    } else if (key === "logout") {
      logout();
      navigate("/login");
    }
  }

  return (
    <AntHeader
      style={{
        display: "flex",
        alignItems: "center",
        justifyContent: "space-between",
        background: isDark ? BRAND_SURFACE_DARK : BRAND_SURFACE_LIGHT,
        padding: "0 16px",
        borderBottom: `1px solid ${token.colorBorderSecondary}`,
      }}
    >
      <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
        <Logo size={32} />
        <Typography.Title level={4} style={{ margin: 0 }}>
          Travel Manager
        </Typography.Title>
      </div>
      <div style={{ display: "flex", alignItems: "center", gap: 16 }}>
        <Button
          type="text"
          shape="circle"
          aria-label={isDark ? "Chuyển sang giao diện sáng" : "Chuyển sang giao diện tối"}
          icon={isDark ? <SunOutlined /> : <MoonOutlined />}
          onClick={toggleMode}
        />
        <Dropdown menu={{ items: menuItems, onClick: handleMenuClick }} placement="bottomRight">
          <span style={{ cursor: "pointer", display: "flex", alignItems: "center", gap: 8 }}>
            <Avatar src={user?.avatarUrl} icon={<UserOutlined />} />
            <span>{user?.displayName}</span>
          </span>
        </Dropdown>
      </div>
    </AntHeader>
  );
}
