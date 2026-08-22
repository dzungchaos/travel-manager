import axiosClient from "./axiosClient";

export function listFriends() {
  return axiosClient.get("/api/v1/friends").then((res) => res.data);
}

export function searchFriends(name) {
  return axiosClient
    .get("/api/v1/friends/search", { params: { name } })
    .then((res) => res.data);
}

export function listPendingRequests() {
  return axiosClient.get("/api/v1/friends/requests").then((res) => res.data);
}

export function sendFriendRequest({ phoneNumber, displayName }) {
  return axiosClient
    .post("/api/v1/friends/requests", { phoneNumber, displayName })
    .then((res) => res.data);
}

export function acceptFriendRequest(friendshipId) {
  return axiosClient
    .put(`/api/v1/friends/requests/${friendshipId}/accept`)
    .then((res) => res.data);
}

export function rejectFriendRequest(friendshipId) {
  return axiosClient.put(`/api/v1/friends/requests/${friendshipId}/reject`);
}

export function unfriend(friendshipId) {
  return axiosClient.delete(`/api/v1/friends/${friendshipId}`);
}
