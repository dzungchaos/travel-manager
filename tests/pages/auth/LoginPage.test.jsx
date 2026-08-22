import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi, beforeEach } from "vitest";
import { AuthProvider } from "../../../src/context/AuthContext";
import LoginPage from "../../../src/pages/auth/LoginPage";

vi.mock("../../../src/api/authApi", () => ({
  login: vi.fn(),
  register: vi.fn(),
  refresh: vi.fn(),
  forgotPassword: vi.fn(),
}));

vi.mock("../../../src/api/userApi", () => ({
  getMyProfile: vi.fn(),
}));

import * as authApi from "../../../src/api/authApi";
import * as userApi from "../../../src/api/userApi";

function renderLoginPage() {
  return render(
    <MemoryRouter initialEntries={["/login"]}>
      <AuthProvider>
        <LoginPage />
      </AuthProvider>
    </MemoryRouter>
  );
}

describe("LoginPage", () => {
  beforeEach(() => {
    localStorage.clear();
    vi.clearAllMocks();
  });

  it("renders phone number and password fields", () => {
    renderLoginPage();
    expect(screen.getByLabelText("Số điện thoại")).toBeInTheDocument();
    expect(screen.getByLabelText("Mật khẩu")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Đăng nhập" })).toBeInTheDocument();
  });

  it("shows a validation error when submitting an empty form", async () => {
    const user = userEvent.setup();
    renderLoginPage();

    await user.click(screen.getByRole("button", { name: "Đăng nhập" }));

    expect(await screen.findByText("Vui lòng nhập số điện thoại")).toBeInTheDocument();
    expect(authApi.login).not.toHaveBeenCalled();
  });

  it("calls the login API with the entered credentials on submit", async () => {
    authApi.login.mockResolvedValue({ accessToken: "access-token", refreshToken: "refresh-token" });
    userApi.getMyProfile.mockResolvedValue({ id: 1, displayName: "Alice", phoneNumber: "0900000001" });

    const user = userEvent.setup();
    renderLoginPage();

    await user.type(screen.getByLabelText("Số điện thoại"), "0900000001");
    await user.type(screen.getByLabelText("Mật khẩu"), "secret123");
    await user.click(screen.getByRole("button", { name: "Đăng nhập" }));

    await waitFor(() =>
      expect(authApi.login).toHaveBeenCalledWith({ phoneNumber: "0900000001", password: "secret123" })
    );
  });
});
