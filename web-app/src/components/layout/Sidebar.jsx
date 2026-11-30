import { Layout, Menu } from "antd";
import { TeamOutlined, UserOutlined, CompassOutlined, WalletOutlined } from "@ant-design/icons";
import { useLocation, useNavigate } from "react-router-dom";
import { useThemeMode } from "../../context/ThemeContext";
import { BRAND_SURFACE_DARK, BRAND_SURFACE_LIGHT } from "../../theme/brandColors";

const { Sider } = Layout;

const ITEMS = [
  { key: "/trips", icon: <CompassOutlined />, label: "Chuyến đi" },
  { key: "/finance", icon: <WalletOutlined />, label: "Chi tiêu cá nhân" },
  { key: "/friends", icon: <TeamOutlined />, label: "Bạn bè" },
  { key: "/profile", icon: <UserOutlined />, label: "Hồ sơ cá nhân" },
];

/**
 * App sidebar navigation — rendered by `AppLayout` next to the content column on every
 * authenticated screen. Links to Chuyến đi (`/trips`), Chi tiêu cá nhân (`/finance`), Bạn bè
 * (`/friends`), and Hồ sơ cá nhân (`/profile`); the selected item is derived from the current
 * URL path (`useLocation`), not local state. Collapses to a hidden drawer below the `lg`
 * breakpoint (antd `Layout.Sider`'s `breakpoint="lg"`), which is this app's mobile-responsive
 * strategy for the nav (see web-app/CLAUDE.md §2/§6).
 *
 * No props. Reads `isDark` from `ThemeContext` to pick the brand-surface background colour.
 */
export default function Sidebar() {
  const navigate = useNavigate();
  const location = useLocation();
  const { isDark } = useThemeMode();

  const selectedKey = ITEMS.find((item) => location.pathname.startsWith(item.key))?.key ?? "/trips";

  return (
    <Sider
      breakpoint="lg"
      collapsedWidth="0"
      style={{ background: isDark ? BRAND_SURFACE_DARK : BRAND_SURFACE_LIGHT }}
    >
      <Menu
        mode="inline"
        theme={isDark ? "dark" : "light"}
        selectedKeys={[selectedKey]}
        items={ITEMS}
        onClick={({ key }) => navigate(key)}
        style={{ height: "100%", borderRight: 0, background: "transparent" }}
      />
    </Sider>
  );
}
