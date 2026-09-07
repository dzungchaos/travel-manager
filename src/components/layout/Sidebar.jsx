import { Layout, Menu } from "antd";
import { TeamOutlined, UserOutlined, CompassOutlined, WalletOutlined } from "@ant-design/icons";
import { useLocation, useNavigate } from "react-router-dom";

const { Sider } = Layout;

const ITEMS = [
  { key: "/trips", icon: <CompassOutlined />, label: "Chuyến đi" },
  { key: "/finance", icon: <WalletOutlined />, label: "Chi tiêu cá nhân" },
  { key: "/friends", icon: <TeamOutlined />, label: "Bạn bè" },
  { key: "/profile", icon: <UserOutlined />, label: "Hồ sơ cá nhân" },
];

export default function Sidebar() {
  const navigate = useNavigate();
  const location = useLocation();

  const selectedKey = ITEMS.find((item) => location.pathname.startsWith(item.key))?.key ?? "/trips";

  return (
    <Sider breakpoint="lg" collapsedWidth="0" theme="light">
      <Menu
        mode="inline"
        selectedKeys={[selectedKey]}
        items={ITEMS}
        onClick={({ key }) => navigate(key)}
        style={{ height: "100%", borderRight: 0 }}
      />
    </Sider>
  );
}
