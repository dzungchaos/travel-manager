import axiosClient from "./axiosClient";

export function register({ phoneNumber, password, displayName }) {
  return axiosClient
    .post("/api/v1/auth/register", { phoneNumber, password, displayName })
    .then((res) => res.data);
}

export function login({ phoneNumber, password }) {
  return axiosClient
    .post("/api/v1/auth/login", { phoneNumber, password })
    .then((res) => res.data);
}

export function refresh(refreshToken) {
  return axiosClient
    .post("/api/v1/auth/refresh", { refreshToken })
    .then((res) => res.data);
}

export function forgotPassword(phoneNumber) {
  return axiosClient.post("/api/v1/auth/forgot-password", { phoneNumber });
}
