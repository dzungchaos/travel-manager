// Access token lives in memory only (module-level variable, lost on page reload — restored
// via a refresh-token call on app bootstrap). Refresh token is persisted to localStorage so
// the user isn't forced to log in again on every reload.
//
// Trade-off (see README.md "Bảo mật token"): storing the refresh token in localStorage means
// an XSS vulnerability could steal it. The ideal fix is an httpOnly cookie set by the backend,
// which none of the services currently support (out of scope for this repo alone — it needs
// gateway-service/user-service changes too). Accepted as a conscious risk for this <50-user
// trusted family/friends app per docs/CLAUDE.md's low-threat-model design.
const REFRESH_TOKEN_KEY = "travel_manager_refresh_token";

let accessToken = null;

export function getAccessToken() {
  return accessToken;
}

export function setAccessToken(token) {
  accessToken = token;
}

export function getRefreshToken() {
  return localStorage.getItem(REFRESH_TOKEN_KEY);
}

export function setRefreshToken(token) {
  if (token) {
    localStorage.setItem(REFRESH_TOKEN_KEY, token);
  } else {
    localStorage.removeItem(REFRESH_TOKEN_KEY);
  }
}

export function clearTokens() {
  accessToken = null;
  setRefreshToken(null);
}
