import axiosClient from "./axiosClient";

/**
 * Auth endpoints (public routes, `gateway-service` forwards straight through to `user-service`
 * without requiring a bearer token). Called from `AuthContext` (login/register/logout on user
 * action, refresh internally via `axiosClient.refreshTokens`) and `ForgotPasswordScreen`.
 */

export interface AuthTokens {
  accessToken: string;
  refreshToken: string;
}

/**
 * `POST /api/v1/auth/register` — creates the account and returns a token pair, same shape as
 * {@link login}. Called from `RegisterScreen`'s submit handler (via `AuthContext.register`) after
 * client-side validation (all fields present, password >= 6 chars).
 */
export function register(input: { phoneNumber: string; password: string; displayName: string }) {
  return axiosClient.post<AuthTokens>("/api/v1/auth/register", input).then((res) => res.data);
}

/**
 * `POST /api/v1/auth/login` — verifies phone number + password and returns a fresh token pair.
 * Called from `LoginScreen`'s submit handler (via `AuthContext.login`).
 */
export function login(input: { phoneNumber: string; password: string }) {
  return axiosClient.post<AuthTokens>("/api/v1/auth/login", input).then((res) => res.data);
}

/**
 * `POST /api/v1/auth/refresh` — exchanges a (single-use, rotating) refresh token for a new token
 * pair. Not called directly by screens: every caller in this app goes through
 * `axiosClient.refreshTokens()` instead, which dedupes concurrent callers into one in-flight
 * request — see that module for why calling this function directly from two places at once would
 * cause one of them to fail with 401.
 */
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

/**
 * `POST /api/v1/auth/forgot-password` — queues a reset request that notifies the admin over
 * Telegram (docs/ARCHITECTURE.md §5); there is no OTP/email flow. Called from
 * `ForgotPasswordScreen`'s submit handler. Always resolves to 202 regardless of whether the phone
 * number exists, so the caller cannot use the response to enumerate registered accounts.
 */
export function forgotPassword(phoneNumber: string) {
  return axiosClient.post("/api/v1/auth/forgot-password", { phoneNumber });
}
