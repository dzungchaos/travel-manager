import { File, Paths } from "expo-file-system";
import axiosClient, { refreshTokens } from "./axiosClient";
import { getAccessToken } from "./tokenStore";

/**
 * `trip-service` endpoints for trips, members, settlement and notes, reached through the Gateway
 * like every other API call in this app. See `docs/ARCHITECTURE.md` §6–§9 for the server-side
 * flows these wrap (cross-service member validation, the netting algorithm, the Excel export).
 */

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

/** One minimal-count debt: `fromUserId` owes `toUserId` `amount` (in `Settlement.currency`). The
 * pairing itself is not stable across recomputations (adding/removing an expense can reshuffle
 * which pairs of people settle directly) — see the "Xác nhận đã trả" note on {@link Settlement}. */
export interface SettlementTransaction {
  fromUserId: number;
  fromDisplayName: string;
  toUserId: number;
  toDisplayName: string;
  amount: number;
}

/** Result of the trip's debt-simplification computation — the minimal set of payments that would
 * settle every balance, all converted to one `currency`. Returned fresh (recomputed) by both
 * {@link getSettlement} and {@link confirmSettlementPayment}, so the UI never has to merge a
 * partial update into stale state after confirming a payment. */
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

/**
 * `GET /api/v1/trips` — lists the caller's trips, optionally filtered by name and/or date range.
 * Called from `useTrips` (used by `TripListScreen`).
 */
export function listTrips(filter: { name?: string; startDate?: string; endDate?: string } = {}) {
  return axiosClient.get<Trip[]>("/api/v1/trips", { params: filter }).then((res) => res.data);
}

/**
 * `GET /api/v1/trips/{tripId}` — a single trip's details. Called from `TripDetailScreen` on mount.
 */
export function getTrip(tripId: number) {
  return axiosClient.get<Trip>(`/api/v1/trips/${tripId}`).then((res) => res.data);
}

/**
 * `POST /api/v1/trips` — creates a trip; the server adds the caller as its first member
 * automatically. Called from `CreateTripScreen`'s submit handler, which then navigates straight
 * into the new trip's `TripDetailScreen`.
 */
export function createTrip(input: { name: string; startDate: string; endDate: string; defaultCurrency: string }) {
  return axiosClient.post<Trip>("/api/v1/trips", input).then((res) => res.data);
}

/**
 * `GET /api/v1/trips/{tripId}/members` — lists a trip's members. Called from `TripDetailScreen`
 * (feeds `TripMemberPicker`) and by `ExpenseFormScreen`/`ExpenseListScreen` to resolve payer/split
 * display names.
 */
export function listTripMembers(tripId: number) {
  return axiosClient.get<TripMember[]>(`/api/v1/trips/${tripId}/members`).then((res) => res.data);
}

/**
 * `POST /api/v1/trips/{tripId}/members` — adds an existing friend as a trip member; the server
 * rejects `friendUserId`s that are not an accepted friend of the caller. Called from
 * `TripMemberPicker`'s "Thêm" button, after `friendApi.searchFriends` found the candidate.
 */
export function addTripMember(tripId: number, friendUserId: number) {
  return axiosClient
    .post<TripMember>(`/api/v1/trips/${tripId}/members`, { friendUserId })
    .then((res) => res.data);
}

/**
 * `GET /api/v1/trips/{tripId}/settlement` — the trip's current debt-simplification result (who
 * owes whom, minimal transaction count, all amounts converted to the trip's `defaultCurrency` —
 * see docs/ARCHITECTURE.md §8 for the netting algorithm). Called from `SettlementScreen` on mount.
 */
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

/**
 * `GET /api/v1/trips/{tripId}/notes` — lists a trip's free-text notes. Called from
 * `TripNotesScreen` on mount and after every add/delete.
 */
export function listTripNotes(tripId: number) {
  return axiosClient.get<TripNote[]>(`/api/v1/trips/${tripId}/notes`).then((res) => res.data);
}

/**
 * `POST /api/v1/trips/{tripId}/notes` — adds a note (max 2000 chars, enforced server-side).
 * Called from `TripNotesScreen`'s "Thêm ghi chú" button.
 */
export function createTripNote(tripId: number, content: string) {
  return axiosClient.post<TripNote>(`/api/v1/trips/${tripId}/notes`, { content }).then((res) => res.data);
}

/**
 * `DELETE /api/v1/trips/{tripId}/notes/{noteId}` — removes a note. Any trip member may delete any
 * note, not just their own (mobile-app/CLAUDE.md §6.6 — no per-note ownership in this app). Called
 * from `TripNotesScreen`'s delete icon on each row.
 */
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
