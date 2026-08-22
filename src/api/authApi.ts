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

export function forgotPassword(phoneNumber: string) {
  return axiosClient.post("/api/v1/auth/forgot-password", { phoneNumber });
}
