import axiosClient from "./axiosClient";

/** Own-profile shape, returned by `getMyProfile`/`updateMyProfile` — includes fields (phone
 * number, `createdAt`) only the account holder should see. */
export interface UserProfile {
  id: number;
  phoneNumber: string;
  displayName: string;
  avatarUrl?: string;
  createdAt: string;
}

/** What another user's profile looks like when looked up by id or phone — deliberately narrower
 * than {@link UserProfile} (no phone number/creation date) since these come from lookups other
 * users trigger (friend search, resolving a display name). */
export interface PublicUser {
  id: number;
  displayName: string;
  avatarUrl?: string;
}

/**
 * `GET /api/v1/users/me` — the signed-in user's own profile. Called on login/register bootstrap
 * (`AuthContext`) and by `ProfileScreen.refreshProfile` after saving an edit.
 */
export function getMyProfile() {
  return axiosClient.get<UserProfile>("/api/v1/users/me").then((res) => res.data);
}

/**
 * `PUT /api/v1/users/me` — updates display name and/or avatar URL. Called from `ProfileScreen`'s
 * "Lưu thay đổi" button; the caller re-fetches via `getMyProfile` afterwards rather than trusting
 * the response, so `AuthContext`'s `user` state and the server never disagree.
 */
export function updateMyProfile(input: { displayName: string; avatarUrl?: string }) {
  return axiosClient.put<UserProfile>("/api/v1/users/me", input).then((res) => res.data);
}

/**
 * `PUT /api/v1/users/me/password` — changes the password given the current one. Called from
 * `ChangePasswordScreen`'s submit handler, reached from `ProfileScreen`.
 */
export function changePassword(input: { oldPassword: string; newPassword: string }) {
  return axiosClient.put("/api/v1/users/me/password", input);
}

/**
 * `GET /api/v1/users/{userId}` — looks up another user's public profile by id. Currently unused by
 * any screen directly (display names elsewhere come already resolved, e.g. via `tripApi`'s member/
 * settlement responses) — kept as the counterpart to {@link searchByPhone} for completeness of the
 * user-lookup surface.
 */
export function getPublicProfile(userId: number) {
  return axiosClient.get<PublicUser>(`/api/v1/users/${userId}`).then((res) => res.data);
}

/**
 * `GET /api/v1/users/search?phone=` — looks up a user by exact phone number. Called from
 * `FriendsScreen`'s "Gửi lời mời kết bạn" modal so the sender can confirm the found display name
 * before actually sending a request (`friendApi.sendFriendRequest`) — distinct from
 * `friendApi.searchFriends`, which searches by name among already-accepted friends.
 */
export function searchByPhone(phone: string) {
  return axiosClient.get<PublicUser>("/api/v1/users/search", { params: { phone } }).then((res) => res.data);
}
