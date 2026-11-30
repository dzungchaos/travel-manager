import { Navigate, Outlet, useLocation } from "react-router-dom";
import { Spin } from "antd";
import { useAuth } from "../hooks/useAuth";

/**
 * Route guard used as the parent element of every authenticated route in `AppRouter`. Renders a
 * centered `Spin` while `AuthContext`'s bootstrap (silent-refresh) is still settling, redirects
 * to `/login` (preserving the attempted location in router state, so `LoginPage` can send the
 * user back) once it's clear there's no session, and otherwise renders the matched child route
 * via `Outlet`.
 */
export default function ProtectedRoute() {
  const { isAuthenticated, isLoading } = useAuth();
  const location = useLocation();

  if (isLoading) {
    return (
      <div style={{ display: "flex", justifyContent: "center", alignItems: "center", height: "100vh" }}>
        <Spin size="large" />
      </div>
    );
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  return <Outlet />;
}
