// Access token lives in memory only (module-level variable, lost on page reload — restored
// via a refresh-token call on app bootstrap, using the httpOnly cookie below).
//
// The refresh token itself is NOT handled here anymore (2026-08-23 security fix, see
// README.md "Bảo mật token"): it's set/read by the backend as an httpOnly, Secure,
// SameSite=None cookie (`refreshToken`, scoped to /api/v1/auth) that this JS code can never
// read, write, or steal via XSS — the browser attaches it automatically to requests with
// `withCredentials: true` (see axiosClient.js). This closes the localStorage-based XSS
// exposure that was previously an accepted, documented trade-off.
let accessToken = null;

export function getAccessToken() {
  return accessToken;
}

export function setAccessToken(token) {
  accessToken = token;
}

export function clearTokens() {
  accessToken = null;
}
