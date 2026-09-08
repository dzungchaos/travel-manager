import axiosClient from "./axiosClient";

/** One friendship row from the caller's point of view. `status` is `"PENDING"` for a request not
 * yet accepted (shown in `FriendsScreen`'s "Lời mời" tab) or `"ACCEPTED"` for a settled friendship
 * (shown in the "Bạn bè" tab and usable as a trip member via `TripMemberPicker`). */
export interface Friend {
  friendshipId: number;
  userId: number;
  displayName: string;
  phoneNumber: string;
  status: "PENDING" | "ACCEPTED";
}

/**
 * `GET /api/v1/friends` — the caller's accepted friends. Called by `FriendsScreen` on mount/reload
 * (its "Bạn bè" tab).
 */
export function listFriends() {
  return axiosClient.get<Friend[]>("/api/v1/friends").then((res) => res.data);
}

/** Searches within the caller's existing accepted friends by name — used by
 * TripMemberPicker (adding someone already a friend as a trip member), not the
 * "add a new friend" flow (that searches by phone via userApi.searchByPhone). */
export function searchFriends(name: string) {
  return axiosClient.get<Friend[]>("/api/v1/friends/search", { params: { name } }).then((res) => res.data);
}

/**
 * `GET /api/v1/friends/requests` — requests received by the caller, awaiting accept/reject.
 * Called by `FriendsScreen` on mount/reload (its "Lời mời" tab).
 */
export function listPendingRequests() {
  return axiosClient.get<Friend[]>("/api/v1/friends/requests").then((res) => res.data);
}

/**
 * `POST /api/v1/friends/requests` — sends a friend request by phone number. Called from
 * `FriendsScreen`'s "Gửi lời mời" modal, after the user has confirmed the name resolved by
 * `userApi.searchByPhone`.
 */
export function sendFriendRequest(phoneNumber: string) {
  return axiosClient.post<Friend>("/api/v1/friends/requests", { phoneNumber }).then((res) => res.data);
}

/**
 * `PUT /api/v1/friends/requests/{friendshipId}/accept` — accepts a pending incoming request.
 * Called from `FriendsScreen`'s "Chấp nhận" button in the "Lời mời" tab.
 */
export function acceptFriendRequest(friendshipId: number) {
  return axiosClient.put<Friend>(`/api/v1/friends/requests/${friendshipId}/accept`).then((res) => res.data);
}

/**
 * `PUT /api/v1/friends/requests/{friendshipId}/reject` — declines a pending incoming request.
 * Called from `FriendsScreen`'s "Từ chối" button.
 */
export function rejectFriendRequest(friendshipId: number) {
  return axiosClient.put(`/api/v1/friends/requests/${friendshipId}/reject`);
}

/**
 * `DELETE /api/v1/friends/{friendshipId}` — removes an accepted friendship. Called from
 * `FriendsScreen`'s "Hủy kết bạn" button.
 */
export function unfriend(friendshipId: number) {
  return axiosClient.delete(`/api/v1/friends/${friendshipId}`);
}
