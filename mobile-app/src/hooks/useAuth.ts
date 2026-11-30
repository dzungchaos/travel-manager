/**
 * The app's auth hook — `user`, `isAuthenticated`, `isLoading`, and the login/register/logout/
 * refreshProfile actions. A thin re-export of `AuthContext`'s consumer hook under the conventional
 * `useX` name used by every other hook in `src/hooks/`; see `AuthContext.tsx` for full docs on the
 * state it manages and its cleanup behaviour. Must be called under `AuthProvider` (mounted in
 * `App.tsx`) or it throws.
 */
export { useAuthContext as useAuth } from "../context/AuthContext";
