import { createContext, useCallback, useContext, useEffect, useState } from "react";
import * as authApi from "../api/authApi";
import * as userApi from "../api/userApi";
import { refreshTokens, setOnAuthFailure } from "../api/axiosClient";
import { clearTokens, setAccessToken } from "../api/tokenStore";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  // True until the initial silent-refresh bootstrap (below) settles, so routing/UI can
  // avoid flashing the login page before we've had a chance to restore the session.
  const [isLoading, setIsLoading] = useState(true);

  const logout = useCallback(async () => {
    try {
      // Revokes the refresh token server-side and clears its cookie — since the cookie is
      // httpOnly (2026-08-23 security fix), plain client-side JS can't just "forget" it
      // locally anymore the way the old localStorage-based logout worked.
      await authApi.logout();
    } catch {
      // Best-effort — still clear local state below even if the network call failed, so the
      // UI reflects "logged out" regardless (the cookie may linger server-side until it
      // naturally expires, but the access token and in-memory session are gone either way).
    }
    clearTokens();
    setUser(null);
  }, []);

  useEffect(() => {
    setOnAuthFailure(() => {
      clearTokens();
      setUser(null);
    });
  }, []);

  // Access token lives in memory only, so a page reload loses it — restore the session by
  // attempting a silent refresh. There's no client-side way to check "is there a refresh
  // token" anymore (it's an httpOnly cookie, invisible to JS) — the refresh call itself is
  // the check: it 401s harmlessly if there's no valid cookie (first-time visitor, expired,
  // or already logged out).
  useEffect(() => {
    async function bootstrap() {
      try {
        // Goes through the shared refreshTokens() (not authApi.refresh() directly) so this
        // races safely against any concurrent refresh the axios interceptor might trigger —
        // the backend's refresh token is single-use, so two independent calls with the same
        // stored token would otherwise have one succeed and one fail with 401.
        await refreshTokens();
        setUser(await userApi.getMyProfile());
      } catch {
        clearTokens();
      } finally {
        setIsLoading(false);
      }
    }
    bootstrap();
  }, []);

  const login = useCallback(async ({ phoneNumber, password }) => {
    const tokens = await authApi.login({ phoneNumber, password });
    setAccessToken(tokens.accessToken);
    const profile = await userApi.getMyProfile();
    setUser(profile);
    return profile;
  }, []);

  const register = useCallback(async ({ phoneNumber, password, displayName }) => {
    const tokens = await authApi.register({ phoneNumber, password, displayName });
    setAccessToken(tokens.accessToken);
    const profile = await userApi.getMyProfile();
    setUser(profile);
    return profile;
  }, []);

  const refreshProfile = useCallback(async () => {
    const profile = await userApi.getMyProfile();
    setUser(profile);
    return profile;
  }, []);

  const value = {
    user,
    isAuthenticated: Boolean(user),
    isLoading,
    login,
    register,
    logout,
    refreshProfile,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuthContext() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuthContext must be used within an AuthProvider");
  }
  return context;
}
