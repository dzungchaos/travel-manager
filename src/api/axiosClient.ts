import axios from "axios";
import {
  clearTokens,
  getAccessToken,
  getRefreshToken,
  setAccessToken,
  setRefreshToken,
} from "./tokenStore";

const baseURL = process.env.EXPO_PUBLIC_GATEWAY_BASE_URL;

const axiosClient = axios.create({ baseURL });

axiosClient.interceptors.request.use((config) => {
  const token = getAccessToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// Fires when refresh also fails (or there's no refresh token) — AuthProvider wires this up
// to clear the current user and fall back to the auth navigator. A plain axios interceptor
// can't call React hooks directly, hence this small callback indirection.
let onAuthFailure: (() => void) | null = null;

/** Pass `null` to detach (AuthProvider does this on unmount so this module-level slot never
 * keeps a closure over an unmounted component alive). */
export function setOnAuthFailure(handler: (() => void) | null): void {
  onAuthFailure = handler;
}

// The backend rotates refresh tokens (single-use — each call revokes the old one), so any
// two callers racing with the *same* stored token would have one succeed and one fail with
// 401. This shared in-flight promise is the single choke point every caller in the app goes
// through — the 401 response interceptor below, and AuthContext's bootstrap-on-mount — so
// concurrent refreshes never fire more than one real refresh call. (Same fix applied to
// web-app after finding this race there via React StrictMode's double effect invocation.)
let refreshPromise: Promise<{ accessToken: string; refreshToken: string }> | null = null;

export function refreshTokens(): Promise<{ accessToken: string; refreshToken: string }> {
  if (!refreshPromise) {
    refreshPromise = getRefreshToken()
      .then((currentRefreshToken) => {
        if (!currentRefreshToken) {
          throw new Error("No refresh token");
        }
        return axios.post(`${baseURL}/api/v1/auth/refresh`, { refreshToken: currentRefreshToken });
      })
      .then(async (response) => {
        setAccessToken(response.data.accessToken);
        await setRefreshToken(response.data.refreshToken);
        return response.data;
      })
      .finally(() => {
        refreshPromise = null;
      });
  }
  return refreshPromise;
}

axiosClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;
    const status = error.response?.status;
    const isAuthRoute = originalRequest?.url?.startsWith("/api/v1/auth/");

    if (status !== 401 || isAuthRoute || originalRequest._retry) {
      return Promise.reject(error);
    }
    originalRequest._retry = true;

    try {
      const { accessToken } = await refreshTokens();
      originalRequest.headers.Authorization = `Bearer ${accessToken}`;
      return axiosClient(originalRequest);
    } catch (refreshError) {
      await clearTokens();
      onAuthFailure?.();
      return Promise.reject(refreshError);
    }
  }
);

export default axiosClient;
