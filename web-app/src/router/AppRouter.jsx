import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import AppLayout from "../components/layout/AppLayout";
import ProtectedRoute from "./ProtectedRoute";
import LoginPage from "../pages/auth/LoginPage";
import RegisterPage from "../pages/auth/RegisterPage";
import ForgotPasswordPage from "../pages/auth/ForgotPasswordPage";
import ProfilePage from "../pages/profile/ProfilePage";
import ChangePasswordPage from "../pages/profile/ChangePasswordPage";
import FriendsPage from "../pages/friends/FriendsPage";
import FinancePage from "../pages/finance/FinancePage";
import TripListPage from "../pages/trips/TripListPage";
import CreateTripPage from "../pages/trips/CreateTripPage";
import TripDetailPage from "../pages/trips/TripDetailPage";
import NotFoundPage from "../pages/NotFoundPage";

/**
 * The app's route table, mounted once by `App.jsx`. Public routes (`/login`, `/register`,
 * `/forgot-password`) render standalone; every other route is nested under `ProtectedRoute`
 * (redirects to `/login` when not authenticated) and `AppLayout` (header + sidebar chrome).
 * `*` falls back to `NotFoundPage`.
 */
export default function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />

        <Route element={<ProtectedRoute />}>
          <Route element={<AppLayout />}>
            <Route path="/" element={<Navigate to="/trips" replace />} />
            <Route path="/profile" element={<ProfilePage />} />
            <Route path="/profile/password" element={<ChangePasswordPage />} />
            <Route path="/friends" element={<FriendsPage />} />
            <Route path="/finance" element={<FinancePage />} />
            <Route path="/trips" element={<TripListPage />} />
            <Route path="/trips/new" element={<CreateTripPage />} />
            <Route path="/trips/:tripId" element={<TripDetailPage />} />
          </Route>
        </Route>

        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </BrowserRouter>
  );
}
