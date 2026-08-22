import * as secureStorage from "../storage/secureStorage";

// Same design as web-app's tokenStore.js: access token in memory only (lost on
// app restart, restored via silent-refresh on bootstrap), refresh token persisted
// — here in the OS keychain/keystore via expo-secure-store rather than
// localStorage, which is the whole reason mobile doesn't inherit web-app's XSS
// trade-off (see mobile-app/README.md).
const REFRESH_TOKEN_KEY = "travel_manager_refresh_token";

let accessToken: string | null = null;

export function getAccessToken(): string | null {
  return accessToken;
}

export function setAccessToken(token: string | null): void {
  accessToken = token;
}

export function getRefreshToken(): Promise<string | null> {
  return secureStorage.getItem(REFRESH_TOKEN_KEY);
}

export async function setRefreshToken(token: string | null): Promise<void> {
  if (token) {
    await secureStorage.setItem(REFRESH_TOKEN_KEY, token);
  } else {
    await secureStorage.deleteItem(REFRESH_TOKEN_KEY);
  }
}

export async function clearTokens(): Promise<void> {
  accessToken = null;
  await setRefreshToken(null);
}
