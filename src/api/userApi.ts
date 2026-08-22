import axiosClient from "./axiosClient";

export interface UserProfile {
  id: number;
  phoneNumber: string;
  displayName: string;
  avatarUrl?: string;
  createdAt: string;
}

export interface PublicUser {
  id: number;
  displayName: string;
  avatarUrl?: string;
}

export function getMyProfile() {
  return axiosClient.get<UserProfile>("/api/v1/users/me").then((res) => res.data);
}

export function updateMyProfile(input: { displayName: string; avatarUrl?: string }) {
  return axiosClient.put<UserProfile>("/api/v1/users/me", input).then((res) => res.data);
}

export function changePassword(input: { oldPassword: string; newPassword: string }) {
  return axiosClient.put("/api/v1/users/me/password", input);
}

export function getPublicProfile(userId: number) {
  return axiosClient.get<PublicUser>(`/api/v1/users/${userId}`).then((res) => res.data);
}

export function searchByPhone(phone: string) {
  return axiosClient.get<PublicUser>("/api/v1/users/search", { params: { phone } }).then((res) => res.data);
}
