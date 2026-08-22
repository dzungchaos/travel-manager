import React, { createContext, useCallback, useContext, useEffect, useState } from "react";
import * as authApi from "../api/authApi";
import * as userApi from "../api/userApi";
import { refreshTokens, setOnAuthFailure } from "../api/axiosClient";
import { clearTokens, getRefreshToken, setAccessToken, setRefreshToken } from "../api/tokenStore";
import type { UserProfile } from "../api/userApi";

interface AuthContextValue {
  user: UserProfile | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  login: (input: { phoneNumber: string; password: string }) => Promise<UserProfile>;
  register: (input: { phoneNumber: string; password: string; displayName: string }) => Promise<UserProfile>;
  logout: () => Promise<void>;
  refreshProfile: () => Promise<UserProfile>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(null);
  // True until the initial silent-refresh bootstrap (below) settles, so navigation can
  // avoid flashing the auth stack before we've had a chance to restore the session.
  const [isLoading, setIsLoading] = useState(true);

  const logout = useCallback(async () => {
    await clearTokens();
    setUser(null);
  }, []);

  useEffect(() => {
    setOnAuthFailure(() => {
      logout();
    });
  }, [logout]);

  // Access token lives in memory only, so an app restart loses it — restore the session
  // from the persisted (secure-store) refresh token, if any.
  useEffect(() => {
    async function bootstrap() {
      const existingRefreshToken = await getRefreshToken();
      if (!existingRefreshToken) {
        setIsLoading(false);
        return;
      }
      try {
        // Goes through the shared refreshTokens() rather than authApi.refresh() directly —
        // see axiosClient.ts for why (single-use refresh tokens + concurrent-call race).
        await refreshTokens();
        setUser(await userApi.getMyProfile());
      } catch {
        await clearTokens();
      } finally {
        setIsLoading(false);
      }
    }
    bootstrap();
  }, []);

  const login = useCallback(async (input: { phoneNumber: string; password: string }) => {
    const tokens = await authApi.login(input);
    setAccessToken(tokens.accessToken);
    await setRefreshToken(tokens.refreshToken);
    const profile = await userApi.getMyProfile();
    setUser(profile);
    return profile;
  }, []);

  const register = useCallback(
    async (input: { phoneNumber: string; password: string; displayName: string }) => {
      const tokens = await authApi.register(input);
      setAccessToken(tokens.accessToken);
      await setRefreshToken(tokens.refreshToken);
      const profile = await userApi.getMyProfile();
      setUser(profile);
      return profile;
    },
    []
  );

  const refreshProfile = useCallback(async () => {
    const profile = await userApi.getMyProfile();
    setUser(profile);
    return profile;
  }, []);

  const value: AuthContextValue = {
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

export function useAuthContext(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuthContext must be used within an AuthProvider");
  }
  return context;
}
