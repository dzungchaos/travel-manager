/**
 * Re-exports `AuthContext`'s `useAuthContext` under the shorter, conventional hook name
 * `useAuth`. Use this (not `useAuthContext` directly) from components — it's the single access
 * point to the current user, auth status, and `login`/`register`/`logout`/`refreshProfile`.
 * @see {@link ../context/AuthContext.jsx} for what it returns and cleanup behavior.
 */
export { useAuthContext as useAuth } from "../context/AuthContext";
