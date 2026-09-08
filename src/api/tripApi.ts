import { File, Paths } from "expo-file-system";
import axiosClient, { refreshTokens } from "./axiosClient";
import { getAccessToken } from "./tokenStore";

export interface Trip {
  id: number;
  name: string;
  startDate: string;
  endDate: string;
  defaultCurrency: string;
  ownerId: number;
  memberCount: number;
  createdAt: string;
}

export interface TripMember {
  userId: number;
  displayName: string;
  avatarUrl?: string;
  joinedAt: string;
}

export interface SettlementTransaction {
  fromUserId: number;
  fromDisplayName: string;
  toUserId: number;
  toDisplayName: string;
  amount: number;
}

export interface Settlement {
  currency: string;
  transactions: SettlementTransaction[];
}

export interface TripNote {
  id: number;
  tripId: number;
  content: string;
  createdBy: number;
  createdAt: string;
}

export function listTrips(filter: { name?: string; startDate?: string; endDate?: string } = {}) {
  return axiosClient.get<Trip[]>("/api/v1/trips", { params: filter }).then((res) => res.data);
}

export function getTrip(tripId: number) {
  return axiosClient.get<Trip>(`/api/v1/trips/${tripId}`).then((res) => res.data);
}

export function createTrip(input: { name: string; startDate: string; endDate: string; defaultCurrency: string }) {
  return axiosClient.post<Trip>("/api/v1/trips", input).then((res) => res.data);
}

export function listTripMembers(tripId: number) {
  return axiosClient.get<TripMember[]>(`/api/v1/trips/${tripId}/members`).then((res) => res.data);
}

export function addTripMember(tripId: number, friendUserId: number) {
  return axiosClient
    .post<TripMember>(`/api/v1/trips/${tripId}/members`, { friendUserId })
    .then((res) => res.data);
}

export function getSettlement(tripId: number) {
  return axiosClient.get<Settlement>(`/api/v1/trips/${tripId}/settlement`).then((res) => res.data);
}

/**
 * Confirms a payment received by the current user. `fromUserId` omitted confirms every
 * debt currently owed to the current user in this trip. Only the creditor may confirm —
 * enforced server-side from the JWT, never from a client-supplied user id.
 */
export function confirmSettlementPayment(tripId: number, fromUserId?: number) {
  return axiosClient
    .post<Settlement>(`/api/v1/trips/${tripId}/settlement/payments`, fromUserId ? { fromUserId } : {})
    .then((res) => res.data);
}

export function listTripNotes(tripId: number) {
  return axiosClient.get<TripNote[]>(`/api/v1/trips/${tripId}/notes`).then((res) => res.data);
}

export function createTripNote(tripId: number, content: string) {
  return axiosClient.post<TripNote>(`/api/v1/trips/${tripId}/notes`, { content }).then((res) => res.data);
}

export function deleteTripNote(tripId: number, noteId: number) {
  return axiosClient.delete(`/api/v1/trips/${tripId}/notes/${noteId}`);
}

/**
 * Downloads the expenses+settlement Excel export to a local file and returns its
 * file:// URI, ready to hand to expo-sharing so the user can save/share it (RN has
 * no browser-style "download" — see mobile-app/CLAUDE.md's Linking note for places,
 * same reasoning applies here: hand off to the OS rather than reinvent it).
 * Uses File.downloadFileAsync (a native fetch, not axiosClient) so it can stream
 * straight to disk — that bypasses axiosClient's 401-refresh interceptor, so a
 * single manual retry-after-refresh is done here instead. The filename comes from
 * the backend's Content-Disposition header (destination is the cache directory,
 * not a specific file). `idempotent: true` so re-exporting the same trip overwrites
 * rather than throwing "destination already exists".
 */
export async function exportExpensesExcel(tripId: number): Promise<string> {
  const url = `${process.env.EXPO_PUBLIC_GATEWAY_BASE_URL}/api/v1/trips/${tripId}/expenses/export`;

  const attempt = () => {
    const token = getAccessToken();
    return File.downloadFileAsync(url, Paths.cache, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      idempotent: true,
    });
  };

  try {
    const file = await attempt();
    return file.uri;
  } catch (error) {
    const message = error instanceof Error ? error.message : "";
    if (!message.includes("401")) {
      throw new Error("Không thể xuất file Excel");
    }
    await refreshTokens();
    const file = await attempt();
    return file.uri;
  }
}
