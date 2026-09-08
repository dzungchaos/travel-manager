import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from "react";
import * as authApi from "../api/authApi";
import * as userApi from "../api/userApi";
import { refreshTokens, setOnAuthFailure } from "../api/axiosClient";
import { clearTokens, getRefreshToken, setAccessToken, setRefreshToken } from "../api/tokenStore";
import type { UserProfile } from "../api/userApi";

interface AuthContextValue {
  /** The signed-in user's profile, or `null` when signed out. */
  user: UserProfile | null;
  /** `Boolean(user)` — kept as a separate field so consumers don't have to repeat that check. */
  isAuthenticated: boolean;
  /** True only until the initial bootstrap (silent-refresh from persisted refresh token) settles. */
  isLoading: boolean;
  /** Logs in via `authApi.login`, stores the returned tokens, fetches and stores the profile.
   * Throws on invalid credentials/network failure — callers (e.g. `LoginScreen`) catch and show a
   * message via `extractErrorMessage`. */
  login: (input: { phoneNumber: string; password: string }) => Promise<UserProfile>;
  /** Same shape as {@link login} but via `authApi.register` — used by `RegisterScreen`. */
  register: (input: { phoneNumber: string; password: string; displayName: string }) => Promise<UserProfile>;
  /** Revokes the refresh token server-side (best-effort — a failure here, e.g. offline, is
   * swallowed) and always clears the local session regardless. Used by `ProfileScreen`'s
   * "Đăng xuất" button. */
  logout: () => Promise<void>;
  /** Re-fetches `user` from the server and updates state. Used by `ProfileScreen` after saving a
   * profile edit, so the displayed name/avatar reflect what the server actually persisted. */
  refreshProfile: () => Promise<UserProfile>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

/**
 * Owns the app's session state — the signed-in `user` profile, `isAuthenticated`/`isLoading`, and
 * the login/register/logout/refreshProfile actions. Mounted once near the root of `App.tsx`
 * (outside `FinanceProvider`, since finance data is per-account and needs auth settled first).
 * Consume it via the `useAuth` hook (`src/hooks/useAuth.ts`), not this context directly.
 *
 * **State managed:** `user` (null when signed out), `isAuthenticated` (derived from `user`),
 * `isLoading` (true only during the initial bootstrap below, so `AppNavigator` can avoid flashing
 * the auth stack before a persisted session has had a chance to restore).
 *
 * **Bootstrap on mount:** the access token lives in memory only (see `api/tokenStore.ts`), so an
 * app restart loses it — this provider restores the session from the persisted refresh token (if
 * any) via `refreshTokens()` + `userApi.getMyProfile()`, going through the same shared in-flight
 * promise every other refresh path uses (see `axiosClient.ts`) rather than calling
 * `authApi.refresh()` itself.
 *
 * **Cleanup:** an `isMountedRef` guards every `setState` after an async call, since login/register/
 * bootstrap can outlive a fast unmount; the module-level `onAuthFailure` callback registered with
 * `axiosClient` is explicitly detached on unmount (`setOnAuthFailure(null)`) so that singleton
 * never holds a closure over a dead provider.
 *
 * **This is core, not a feature.** Per mobile-app/CLAUDE.md §6.1, this file must never import from
 * `src/features/**`. A feature that needs to react to logout (e.g. the finance feature wiping its
 * local database) watches `isAuthenticated` itself via `useAuth` instead of this provider calling
 * into it — see `FinanceProvider` for that pattern.
 */
export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(null);
  // True until the initial silent-refresh bootstrap (below) settles, so navigation can
  // avoid flashing the auth stack before we've had a chance to restore the session.
  const [isLoading, setIsLoading] = useState(true);
  // Guards against setting state after unmount when an in-flight request resolves late.
  const isMountedRef = useRef(true);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  const logout = useCallback(async () => {
    // Best-effort server-side revoke first: if it fails (offline, server down) we still clear
    // the local session below, so the UI never gets stuck "logged in" because of the network.
    try {
      const refreshToken = await getRefreshToken();
      if (refreshToken) {
        await authApi.logout(refreshToken);
      }
    } catch {
      // Intentionally ignored — see above.
    }
    await clearTokens();
    if (isMountedRef.current) {
      setUser(null);
    }
  }, []);

  useEffect(() => {
    setOnAuthFailure(() => {
      // The refresh token is already known-invalid here, so skip the server round-trip that
      // logout() would make and just drop the local session.
      void clearTokens();
      if (isMountedRef.current) {
        setUser(null);
      }
    });
    // Detach on unmount so the module-level axios interceptor never holds a stale closure
    // over an unmounted provider's setState.
    return () => setOnAuthFailure(null);
  }, []);

  // Access token lives in memory only, so an app restart loses it — restore the session
  // from the persisted (secure-store) refresh token, if any.
  useEffect(() => {
    async function bootstrap() {
      const existingRefreshToken = await getRefreshToken();
      if (!existingRefreshToken) {
        if (isMountedRef.current) {
          setIsLoading(false);
        }
        return;
      }
      try {
        // Goes through the shared refreshTokens() rather than authApi.refresh() directly —
        // see axiosClient.ts for why (single-use refresh tokens + concurrent-call race).
        await refreshTokens();
        const profile = await userApi.getMyProfile();
        if (isMountedRef.current) {
          setUser(profile);
        }
      } catch {
        await clearTokens();
      } finally {
        if (isMountedRef.current) {
          setIsLoading(false);
        }
      }
    }
    void bootstrap();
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

  // Memoised: without this the object identity changes on every provider render, forcing every
  // consumer to re-render even when nothing it uses actually changed.
  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isAuthenticated: Boolean(user),
      isLoading,
      login,
      register,
      logout,
      refreshProfile,
    }),
    [user, isLoading, login, register, logout, refreshProfile]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

/** Reads {@link AuthContext}; throws if called outside an `AuthProvider`. Prefer the `useAuth`
 * alias from `src/hooks/useAuth.ts` at call sites — both resolve to this same function. */
export function useAuthContext(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuthContext must be used within an AuthProvider");
  }
  return context;
}
