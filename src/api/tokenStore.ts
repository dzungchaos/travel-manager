import * as secureStorage from "../storage/secureStorage";

// Same design as web-app's tokenStore.js: access token in memory only (lost on
// app restart, restored via silent-refresh on bootstrap), refresh token persisted
// — here in the OS keychain/keystore via expo-secure-store rather than
// localStorage, which is the whole reason mobile doesn't inherit web-app's XSS
// trade-off (see mobile-app/README.md).
const REFRESH_TOKEN_KEY = "travel_manager_refresh_token";

let accessToken: string | null = null;

/** Synchronous — the access token is a plain in-memory variable, so there is no `await` needed to
 * read it (unlike the refresh token, which lives in secure storage). Null before login/bootstrap
 * or after {@link clearTokens}. */
export function getAccessToken(): string | null {
  return accessToken;
}

/** Sets the in-memory access token; pass `null` to forget it without touching the refresh token
 * (used by {@link clearTokens} and after every successful login/refresh). */
export function setAccessToken(token: string | null): void {
  accessToken = token;
}

/** Reads the persisted refresh token from the OS keychain/keystore, or `null` if never set. */
export function getRefreshToken(): Promise<string | null> {
  return secureStorage.getItem(REFRESH_TOKEN_KEY);
}

/** Persists (or, given `null`, deletes) the refresh token in secure storage. */
export async function setRefreshToken(token: string | null): Promise<void> {
  if (token) {
    await secureStorage.setItem(REFRESH_TOKEN_KEY, token);
  } else {
    await secureStorage.deleteItem(REFRESH_TOKEN_KEY);
  }
}

/** Forgets both tokens locally (in-memory access token + persisted refresh token). Does not call
 * the server — `authApi.logout` is a separate, best-effort revoke `AuthContext.logout` makes
 * before calling this; this function alone is what a 401-refresh-failure falls back to when a
 * server round-trip is pointless because the refresh token is already known-invalid. */
export async function clearTokens(): Promise<void> {
  accessToken = null;
  await setRefreshToken(null);
}
