import { Avatar, Dropdown, Layout, Typography } from "antd";
import { LogoutOutlined, UserOutlined } from "@ant-design/icons";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../hooks/useAuth";

const { Header: AntHeader } = Layout;

export default function Header() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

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
        background: "#fff",
        padding: "0 16px",
        borderBottom: "1px solid #f0f0f0",
      }}
    >
      <Typography.Title level={4} style={{ margin: 0 }}>
        Travel Manager
      </Typography.Title>
      <Dropdown menu={{ items: menuItems, onClick: handleMenuClick }} placement="bottomRight">
        <span style={{ cursor: "pointer", display: "flex", alignItems: "center", gap: 8 }}>
          <Avatar src={user?.avatarUrl} icon={<UserOutlined />} />
          <span>{user?.displayName}</span>
        </span>
      </Dropdown>
    </AntHeader>
  );
}
