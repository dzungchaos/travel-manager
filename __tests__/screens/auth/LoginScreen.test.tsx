import React from "react";
import { render, screen, fireEvent, waitFor } from "@testing-library/react-native";
import LoginScreen from "../../../src/screens/auth/LoginScreen";
import { AuthProvider } from "../../../src/context/AuthContext";

jest.mock("expo-secure-store", () => ({
  getItemAsync: jest.fn().mockResolvedValue(null),
  setItemAsync: jest.fn().mockResolvedValue(undefined),
  deleteItemAsync: jest.fn().mockResolvedValue(undefined),
}));

jest.mock("../../../src/api/authApi", () => ({
  login: jest.fn(),
  register: jest.fn(),
  refresh: jest.fn(),
  forgotPassword: jest.fn(),
}));

jest.mock("../../../src/api/userApi", () => ({
  getMyProfile: jest.fn(),
  updateMyProfile: jest.fn(),
  changePassword: jest.fn(),
  getPublicProfile: jest.fn(),
  searchByPhone: jest.fn(),
}));

import * as authApi from "../../../src/api/authApi";
import * as userApi from "../../../src/api/userApi";

const navigation = { navigate: jest.fn() } as any;
const route = { key: "Login", name: "Login", params: undefined } as any;

async function renderLoginScreen() {
  return render(
    <AuthProvider>
      <LoginScreen navigation={navigation} route={route} />
    </AuthProvider>
  );
}

describe("LoginScreen", () => {
  beforeEach(() => {
    jest.clearAllMocks();
  });

  it("renders phone number and password fields", async () => {
    await renderLoginScreen();
    expect(screen.getByTestId("login-phone-input")).toBeTruthy();
    expect(screen.getByTestId("login-password-input")).toBeTruthy();
    expect(screen.getByTestId("login-submit-button")).toBeTruthy();
  });

  it("shows a validation error when submitting an empty form", async () => {
    await renderLoginScreen();

    await fireEvent.press(screen.getByTestId("login-submit-button"));

    expect(await screen.findByTestId("login-error")).toHaveTextContent(
      "Vui lòng nhập số điện thoại và mật khẩu"
    );
    expect(authApi.login).not.toHaveBeenCalled();
  });

  it("calls the login API with the entered credentials on submit", async () => {
    (authApi.login as jest.Mock).mockResolvedValue({
      accessToken: "access-token",
      refreshToken: "refresh-token",
    });
    (userApi.getMyProfile as jest.Mock).mockResolvedValue({
      id: 1,
      displayName: "Alice",
      phoneNumber: "0900000001",
      createdAt: "2024-01-01T00:00:00Z",
    });

    await renderLoginScreen();

    await fireEvent.changeText(screen.getByTestId("login-phone-input"), "0900000001");
    await fireEvent.changeText(screen.getByTestId("login-password-input"), "secret123");
    await fireEvent.press(screen.getByTestId("login-submit-button"));

    await waitFor(() =>
      expect(authApi.login).toHaveBeenCalledWith({ phoneNumber: "0900000001", password: "secret123" })
    );
  });
});
