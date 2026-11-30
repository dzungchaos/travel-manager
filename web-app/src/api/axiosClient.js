import axios from "axios";
import { clearTokens, getAccessToken, setAccessToken } from "./tokenStore";

const baseURL = import.meta.env.VITE_GATEWAY_BASE_URL;

/**
 * The single axios instance every `api/*.js` module calls through — nothing in this app should
 * call `axios`/`fetch` directly (see web-app/CLAUDE.md §6). Two things happen automatically on
 * every request/response:
 * 1. Request interceptor: attaches `Authorization: Bearer <accessToken>` from `tokenStore`.
 * 2. Response interceptor (below): on a 401 (and not already an `/auth/*` route or a retry),
 *    transparently refreshes the access token once and retries the original request.
 *
 * `withCredentials: true` so the browser sends/accepts the httpOnly refresh-token cookie set by
 * user-service (2026-08-23 security fix) — required on every request, not just `/auth/refresh`,
 * since the cookie also needs to round-trip on login/register/logout to be set/cleared.
 */
const axiosClient = axios.create({ baseURL, withCredentials: true });

axiosClient.interceptors.request.use((config) => {
  const token = getAccessToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// Fires when refresh also fails (or there's no refresh-token cookie) — AuthProvider wires this
// up to clear the current user and redirect to the login page. A plain axios interceptor can't
// call React hooks directly, hence this small callback indirection.
let onAuthFailure = null;

/**
 * Registers the callback the 401-refresh-failure path (below) invokes to clear app-level auth
 * state. `AuthProvider` is the only caller — it registers its handler on mount and passes
 * `null` on unmount to avoid this module-level singleton retaining a stale closure over an
 * unmounted component's `setUser`.
 * @param {(() => void)|null} handler
 */
export function setOnAuthFailure(handler) {
  onAuthFailure = handler;
}

// The backend rotates refresh tokens (single-use — each call revokes the old one), so any
// two callers racing with the *same* stored token will have one succeed and one fail with
// 401. This shared in-flight promise is the single choke point every caller in the app goes
// through — the 401 response interceptor below, and AuthContext's bootstrap-on-mount — so
// concurrent refreshes (e.g. React StrictMode's dev-mode double effect invocation, or two
// requests 401-ing at once) never fire more than one real refresh call.
let refreshPromise = null;

/**
 * Refreshes the access token, deduped so at most one real `/auth/refresh` call is in flight at
 * a time — call this (never `authApi.refresh()` directly) from anywhere that needs a fresh
 * token. Current callers: the 401 response interceptor below, and `AuthContext`'s
 * silent-refresh-on-app-load bootstrap. See the block comment above for why dedup matters.
 * @returns {Promise<{accessToken: string}>}
 */
export function refreshTokens() {
  if (!refreshPromise) {
    // No refreshToken in the body (2026-08-23): the backend reads it from the httpOnly cookie,
    // which this plain axios call — not axiosClient — still needs withCredentials to send.
    refreshPromise = axios
      .post(`${baseURL}/api/v1/auth/refresh`, {}, { withCredentials: true })
      .then((response) => {
        setAccessToken(response.data.accessToken);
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
      clearTokens();
      onAuthFailure?.();
      return Promise.reject(refreshError);
    }
  }
);

export default axiosClient;
