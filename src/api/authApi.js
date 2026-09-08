import axiosClient from "./axiosClient";

/**
 * Registers a new account. Called by `RegisterPage` on form submit. On success the caller
 * (`AuthContext.register`) immediately stores the access token and fetches the profile, so the
 * user is auto-logged-in without a separate login step.
 * @param {{phoneNumber: string, password: string, displayName: string}} data
 * @returns {Promise<{accessToken: string}>} The refresh token is not in the body — it arrives as
 *   an httpOnly `Set-Cookie` the browser stores automatically (see "Bảo mật token" in README.md).
 */
export function register({ phoneNumber, password, displayName }) {
  return axiosClient
    .post("/api/v1/auth/register", { phoneNumber, password, displayName })
    .then((res) => res.data);
}

/**
 * Logs in with phone + password (no OTP in this app). Called by `LoginPage` on form submit.
 * @param {{phoneNumber: string, password: string}} credentials
 * @returns {Promise<{accessToken: string}>} Same cookie note as `register`.
 */
export function login({ phoneNumber, password }) {
  return axiosClient
    .post("/api/v1/auth/login", { phoneNumber, password })
    .then((res) => res.data);
}

// No refreshToken argument (2026-08-23): the backend reads it from the httpOnly cookie the
// browser attaches automatically (withCredentials: true, see axiosClient.js) — this app never
// sees the raw refresh token value anymore.
/**
 * Exchanges the httpOnly refresh-token cookie for a new access token.
 *
 * Not meant to be called directly from UI code — always go through `refreshTokens()` in
 * `axiosClient.js`, which dedupes concurrent callers into a single in-flight request (the
 * backend rotates/one-time-uses refresh tokens, so two independent calls with the same stored
 * token would otherwise race and one would 401). `AuthContext`'s bootstrap effect and the 401
 * response interceptor are the two legitimate callers, both via `refreshTokens()`.
 * @returns {Promise<{accessToken: string}>}
 */
export function refresh() {
  return axiosClient.post("/api/v1/auth/refresh", {}).then((res) => res.data);
}

// Revokes the refresh token server-side and clears its cookie — since the cookie is httpOnly,
// plain client-side JS can no longer just "forget" it locally the way logout used to work.
/**
 * Logs out: revokes the refresh token server-side and clears its cookie. Called by
 * `AuthContext.logout()`, which the "Đăng xuất" menu item in `Header` triggers.
 * @returns {Promise<void>}
 */
export function logout() {
  return axiosClient.post("/api/v1/auth/logout", {});
}

/**
 * Requests a password reset for a phone number (no OTP — this notifies the admin via Telegram,
 * who resets the password out-of-band; see docs/ARCHITECTURE.md §5). Called by
 * `ForgotPasswordPage` on form submit.
 * @param {string} phoneNumber
 * @returns {Promise<void>} 202 regardless of whether the phone number exists, to avoid leaking
 *   which phone numbers are registered.
 */
export function forgotPassword(phoneNumber) {
  return axiosClient.post("/api/v1/auth/forgot-password", { phoneNumber });
}
