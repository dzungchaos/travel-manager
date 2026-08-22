import axiosClient from "./axiosClient";

export interface Friend {
  friendshipId: number;
  userId: number;
  displayName: string;
  phoneNumber: string;
  status: "PENDING" | "ACCEPTED";
}

export function listFriends() {
  return axiosClient.get<Friend[]>("/api/v1/friends").then((res) => res.data);
}

/** Searches within the caller's existing accepted friends by name — used by
 * TripMemberPicker (adding someone already a friend as a trip member), not the
 * "add a new friend" flow (that searches by phone via userApi.searchByPhone). */
export function searchFriends(name: string) {
  return axiosClient.get<Friend[]>("/api/v1/friends/search", { params: { name } }).then((res) => res.data);
}

export function listPendingRequests() {
  return axiosClient.get<Friend[]>("/api/v1/friends/requests").then((res) => res.data);
}

export function sendFriendRequest(phoneNumber: string) {
  return axiosClient.post<Friend>("/api/v1/friends/requests", { phoneNumber }).then((res) => res.data);
}

export function acceptFriendRequest(friendshipId: number) {
  return axiosClient.put<Friend>(`/api/v1/friends/requests/${friendshipId}/accept`).then((res) => res.data);
}

export function rejectFriendRequest(friendshipId: number) {
  return axiosClient.put(`/api/v1/friends/requests/${friendshipId}/reject`);
}

export function unfriend(friendshipId: number) {
  return axiosClient.delete(`/api/v1/friends/${friendshipId}`);
}
