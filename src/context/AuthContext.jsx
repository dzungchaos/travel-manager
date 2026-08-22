import { createContext, useCallback, useContext, useEffect, useState } from "react";
import * as authApi from "../api/authApi";
import * as userApi from "../api/userApi";
import { refreshTokens, setOnAuthFailure } from "../api/axiosClient";
import { clearTokens, getRefreshToken, setAccessToken, setRefreshToken } from "../api/tokenStore";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  // True until the initial silent-refresh bootstrap (below) settles, so routing/UI can
  // avoid flashing the login page before we've had a chance to restore the session.
  const [isLoading, setIsLoading] = useState(true);

  const logout = useCallback(() => {
    clearTokens();
    setUser(null);
  }, []);

  useEffect(() => {
    setOnAuthFailure(logout);
  }, [logout]);

  // Access token lives in memory only, so a page reload loses it — restore the session
  // from the persisted refresh token, if any (see tokenStore.js for the storage trade-off).
  useEffect(() => {
    async function bootstrap() {
      const existingRefreshToken = getRefreshToken();
      if (!existingRefreshToken) {
        setIsLoading(false);
        return;
      }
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
    setRefreshToken(tokens.refreshToken);
    const profile = await userApi.getMyProfile();
    setUser(profile);
    return profile;
  }, []);

  const register = useCallback(async ({ phoneNumber, password, displayName }) => {
    const tokens = await authApi.register({ phoneNumber, password, displayName });
    setAccessToken(tokens.accessToken);
    setRefreshToken(tokens.refreshToken);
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
