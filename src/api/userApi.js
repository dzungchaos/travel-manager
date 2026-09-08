import axiosClient from "./axiosClient";

/**
 * Fetches the current user's own profile. Called by `AuthContext` right after login/register
 * and during the silent-refresh bootstrap on app load, and by `ProfilePage`/`Header` (via
 * `AuthContext`'s `user` state) to render name/avatar.
 * @returns {Promise<object>} `{id, phoneNumber, displayName, avatarUrl}`.
 */
export function getMyProfile() {
  return axiosClient.get("/api/v1/users/me").then((res) => res.data);
}

/**
 * Updates the current user's display name/avatar. Called by `ProfilePage` on form submit; the
 * caller re-fetches the profile afterwards (`AuthContext.refreshProfile()`) so `Header` re-renders
 * with the new values.
 * @param {{displayName: string, avatarUrl?: string}} profile
 * @returns {Promise<object>} The updated profile.
 */
export function updateMyProfile({ displayName, avatarUrl }) {
  return axiosClient
    .put("/api/v1/users/me", { displayName, avatarUrl })
    .then((res) => res.data);
}

/**
 * Changes the current user's password (requires the old one — this is the logged-in change-password
 * flow, distinct from the OTP-less admin-mediated `authApi.forgotPassword`). Called by
 * `ChangePasswordPage` on form submit.
 * @param {{oldPassword: string, newPassword: string}} data
 * @returns {Promise<void>}
 */
export function changePassword({ oldPassword, newPassword }) {
  return axiosClient.put("/api/v1/users/me/password", { oldPassword, newPassword });
}

/**
 * Fetches another user's public profile by id. Currently unused by any page in this repo (no
 * screen links to another user's profile yet) — kept for parity with the backend endpoint and
 * for future use (e.g. viewing a fellow trip member's profile).
 * @param {string|number} userId
 * @returns {Promise<object>} `{id, displayName, avatarUrl}` (no phone number — public view).
 */
export function getPublicProfile(userId) {
  return axiosClient.get(`/api/v1/users/${userId}`).then((res) => res.data);
}

/**
 * Looks up a user by exact phone number. Called by `FriendsPage`'s "Gửi lời mời" modal — the
 * user types a phone number, this confirms who it belongs to *before* a friend request is sent
 * (search-then-confirm, not a blind add).
 * @param {string} phone
 * @returns {Promise<object>} `{id, displayName, avatarUrl}` of the matching user.
 */
export function searchByPhone(phone) {
  return axiosClient.get("/api/v1/users/search", { params: { phone } }).then((res) => res.data);
}
