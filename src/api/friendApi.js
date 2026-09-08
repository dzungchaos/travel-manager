import axiosClient from "./axiosClient";

/**
 * Lists the current user's accepted friends. Called by `FriendsPage` on mount/refresh to fill
 * the "Bạn bè" tab.
 * @param {{signal?: AbortSignal}} [options] - pass an `AbortController`'s signal so the caller
 *   can cancel this request on unmount.
 * @returns {Promise<Array<object>>} `{friendshipId, userId, displayName, phoneNumber}` per friend.
 */
export function listFriends({ signal } = {}) {
  return axiosClient.get("/api/v1/friends", { signal }).then((res) => res.data);
}

/**
 * Searches the current user's friends by (partial) display name. Called by
 * `TripMemberPicker`'s search box — the step for choosing trip members, which only searches
 * within existing friends rather than accepting an arbitrary phone number (docs/CLAUDE.md §6.3).
 * @param {string} name
 * @returns {Promise<Array<object>>} Matching friends, `{userId, displayName}`.
 */
export function searchFriends(name) {
  return axiosClient
    .get("/api/v1/friends/search", { params: { name } })
    .then((res) => res.data);
}

/**
 * Lists pending friend requests addressed to the current user. Called by `FriendsPage` on
 * mount/refresh to fill the "Lời mời đang chờ" tab.
 * @param {{signal?: AbortSignal}} [options]
 * @returns {Promise<Array<object>>} `{friendshipId, displayName, phoneNumber}` per pending request.
 */
export function listPendingRequests({ signal } = {}) {
  return axiosClient.get("/api/v1/friends/requests", { signal }).then((res) => res.data);
}

/**
 * Sends a friend request by phone number. Called by `FriendsPage`'s "Gửi lời mời" modal, after
 * the user has searched for and confirmed the target by phone (search-then-confirm flow —
 * never a blind add by unverified phone/name).
 * @param {{phoneNumber: string, displayName?: string}} request
 * @returns {Promise<object>} The created friendship, `status: "PENDING"`.
 */
export function sendFriendRequest({ phoneNumber, displayName }) {
  return axiosClient
    .post("/api/v1/friends/requests", { phoneNumber, displayName })
    .then((res) => res.data);
}

/**
 * Accepts a pending friend request. Called by `FriendsPage`'s "Chấp nhận" button.
 * @param {string|number} friendshipId
 * @returns {Promise<object>} The friendship, now `status: "ACCEPTED"`.
 */
export function acceptFriendRequest(friendshipId) {
  return axiosClient
    .put(`/api/v1/friends/requests/${friendshipId}/accept`)
    .then((res) => res.data);
}

/**
 * Rejects a pending friend request. Called by `FriendsPage`'s "Từ chối" button.
 * @param {string|number} friendshipId
 * @returns {Promise<void>}
 */
export function rejectFriendRequest(friendshipId) {
  return axiosClient.put(`/api/v1/friends/requests/${friendshipId}/reject`);
}

/**
 * Removes an existing friendship. Called by `FriendsPage`'s "Hủy kết bạn" button.
 * @param {string|number} friendshipId
 * @returns {Promise<void>}
 */
export function unfriend(friendshipId) {
  return axiosClient.delete(`/api/v1/friends/${friendshipId}`);
}
