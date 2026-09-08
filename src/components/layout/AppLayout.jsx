import { Layout } from "antd";
import { Outlet } from "react-router-dom";
import Header from "./Header";
import Sidebar from "./Sidebar";

const { Content } = Layout;

/**
 * Shared chrome for every authenticated screen — `Header` on top, `Sidebar` on the left, and
 * the matched route (via `Outlet`) centered in a max-width content column. Mounted as the
 * parent element of every protected route in `AppRouter`, inside `ProtectedRoute`.
 */
export default function AppLayout() {
  return (
    <Layout style={{ minHeight: "100vh" }}>
      <Header />
      <Layout>
        <Sidebar />
        <Content style={{ padding: 16, maxWidth: 1100, width: "100%", margin: "0 auto" }}>
          <Outlet />
        </Content>
      </Layout>
    </Layout>
  );
}
