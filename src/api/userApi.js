import axiosClient from "./axiosClient";

export function getMyProfile() {
  return axiosClient.get("/api/v1/users/me").then((res) => res.data);
}

export function updateMyProfile({ displayName, avatarUrl }) {
  return axiosClient
    .put("/api/v1/users/me", { displayName, avatarUrl })
    .then((res) => res.data);
}

export function changePassword({ oldPassword, newPassword }) {
  return axiosClient.put("/api/v1/users/me/password", { oldPassword, newPassword });
}

export function getPublicProfile(userId) {
  return axiosClient.get(`/api/v1/users/${userId}`).then((res) => res.data);
}

export function searchByPhone(phone) {
  return axiosClient.get("/api/v1/users/search", { params: { phone } }).then((res) => res.data);
}
