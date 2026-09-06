import axiosClient from "./axiosClient";

export interface AuthTokens {
  accessToken: string;
  refreshToken: string;
}

export function register(input: { phoneNumber: string; password: string; displayName: string }) {
  return axiosClient.post<AuthTokens>("/api/v1/auth/register", input).then((res) => res.data);
}

export function login(input: { phoneNumber: string; password: string }) {
  return axiosClient.post<AuthTokens>("/api/v1/auth/login", input).then((res) => res.data);
}

export function refresh(refreshToken: string) {
  return axiosClient.post<AuthTokens>("/api/v1/auth/refresh", { refreshToken }).then((res) => res.data);
}

/**
 * Revokes the refresh token server-side. The web client relies on an httpOnly cookie here,
 * but this app holds its refresh token in expo-secure-store, so it passes the token in the
 * body — the endpoint accepts either source (docs/ARCHITECTURE.md §15). Without this call,
 * logging out only forgot the token locally while it stayed valid on the server for its full
 * 30-day lifetime.
 */
export function logout(refreshToken: string) {
  return axiosClient.post("/api/v1/auth/logout", { refreshToken });
}

export function forgotPassword(phoneNumber: string) {
  return axiosClient.post("/api/v1/auth/forgot-password", { phoneNumber });
}
