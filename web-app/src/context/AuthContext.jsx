import { createContext, useCallback, useContext, useEffect, useState } from "react";
import * as authApi from "../api/authApi";
import * as userApi from "../api/userApi";
import { refreshTokens, setOnAuthFailure } from "../api/axiosClient";
import { clearTokens, setAccessToken } from "../api/tokenStore";

const AuthContext = createContext(null);

/**
 * Provides app-wide auth state: current user, auth/loading status, and `login`/`register`/
 * `logout`/`refreshProfile`. Wraps the whole app once in `App.jsx` — every screen behind
 * `ProtectedRoute` (and `LoginPage`/`RegisterPage`/`ForgotPasswordPage`) reads it via `useAuth()`.
 *
 * Side effects on mount:
 * - Registers this provider's failure handler with `axiosClient`'s `setOnAuthFailure` (cleared
 *   on unmount, so the module-level singleton in axiosClient.js never keeps a stale closure).
 * - Runs a silent-refresh "bootstrap": since the access token lives in memory only (lost on page
 *   reload) and there is no client-readable way to check for a refresh-token cookie, it always
 *   attempts `refreshTokens()` once, restoring the session on success or leaving `user` null on
 *   failure (first-time visitor, expired/missing cookie). `isLoading` stays true until this
 *   settles, so `ProtectedRoute` can avoid flashing the login page during the check.
 *
 * Cleanup: the bootstrap fetch uses a `cancelled` flag set in the effect's cleanup function, so
 * a response arriving after this provider unmounts (e.g. between tests, which mount/unmount it
 * per test) never calls `setUser`/`setIsLoading` — see feedback_coding_principles.md.
 * @param {{children: import("react").ReactNode}} props
 */
export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  // True until the initial silent-refresh bootstrap (below) settles, so routing/UI can
  // avoid flashing the login page before we've had a chance to restore the session.
  const [isLoading, setIsLoading] = useState(true);

  /**
   * Logs out: revokes the refresh token server-side (best-effort) and clears local auth state.
   * Called by `Header`'s "Đăng xuất" menu item.
   */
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
    // Unregister on unmount — otherwise the module-level singleton in axiosClient.js keeps
    // calling this closure (over a setUser from an unmounted component) after AuthProvider is
    // gone, which is exactly the "listener with no cleanup" leak pattern this rule targets.
    return () => setOnAuthFailure(null);
  }, []);

  // Access token lives in memory only, so a page reload loses it — restore the session by
  // attempting a silent refresh. There's no client-side way to check "is there a refresh
  // token" anymore (it's an httpOnly cookie, invisible to JS) — the refresh call itself is
  // the check: it 401s harmlessly if there's no valid cookie (first-time visitor, expired,
  // or already logged out).
  useEffect(() => {
    // Guards the state updates below against firing after this provider has unmounted (e.g.
    // AuthProvider is mounted/unmounted per test in tests/pages/auth/LoginPage.test.jsx) —
    // memory-leak cleanup per feedback_coding_principles.md.
    let cancelled = false;

    async function bootstrap() {
      try {
        // Goes through the shared refreshTokens() (not authApi.refresh() directly) so this
        // races safely against any concurrent refresh the axios interceptor might trigger —
        // the backend's refresh token is single-use, so two independent calls with the same
        // stored token would otherwise have one succeed and one fail with 401.
        await refreshTokens();
        const profile = await userApi.getMyProfile();
        if (!cancelled) setUser(profile);
      } catch {
        if (!cancelled) clearTokens();
      } finally {
        if (!cancelled) setIsLoading(false);
      }
    }
    bootstrap();

    return () => {
      cancelled = true;
    };
  }, []);

  // login/register/refreshProfile intentionally don't guard against "unmounted while in
  // flight" the way the bootstrap effect above does: they're called directly from a page's
  // submit handler (LoginPage/RegisterPage/ProfilePage), which awaits them and navigates away
  // itself — the component driving the call, not AuthProvider, owns that lifecycle.

  /** Logs in and stores the resulting profile as the current user. Called by `LoginPage` on submit. */
  const login = useCallback(async ({ phoneNumber, password }) => {
    const tokens = await authApi.login({ phoneNumber, password });
    setAccessToken(tokens.accessToken);
    const profile = await userApi.getMyProfile();
    setUser(profile);
    return profile;
  }, []);

  /** Registers a new account and logs in as it. Called by `RegisterPage` on submit. */
  const register = useCallback(async ({ phoneNumber, password, displayName }) => {
    const tokens = await authApi.register({ phoneNumber, password, displayName });
    setAccessToken(tokens.accessToken);
    const profile = await userApi.getMyProfile();
    setUser(profile);
    return profile;
  }, []);

  /**
   * Re-fetches the current user's profile and updates `user`. Called by `ProfilePage` after a
   * successful `userApi.updateMyProfile()`, so `Header`'s avatar/name re-render with the new values.
   */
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

/**
 * Reads the `AuthContext` value. Prefer the `useAuth` alias (`hooks/useAuth.js`) from
 * components; this is the underlying implementation.
 * @returns {{user: object|null, isAuthenticated: boolean, isLoading: boolean, login: Function,
 *   register: Function, logout: Function, refreshProfile: Function}}
 * @throws {Error} If called outside an `AuthProvider`.
 */
export function useAuthContext() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuthContext must be used within an AuthProvider");
  }
  return context;
}
