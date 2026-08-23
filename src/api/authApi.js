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

// No refreshToken argument (2026-08-23): the backend reads it from the httpOnly cookie the
// browser attaches automatically (withCredentials: true, see axiosClient.js) — this app never
// sees the raw refresh token value anymore.
export function refresh() {
  return axiosClient.post("/api/v1/auth/refresh", {}).then((res) => res.data);
}

// Revokes the refresh token server-side and clears its cookie — since the cookie is httpOnly,
// plain client-side JS can no longer just "forget" it locally the way logout used to work.
export function logout() {
  return axiosClient.post("/api/v1/auth/logout", {});
}

export function forgotPassword(phoneNumber) {
  return axiosClient.post("/api/v1/auth/forgot-password", { phoneNumber });
}
