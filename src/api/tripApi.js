import axiosClient from "./axiosClient";

/**
 * Lists trips visible to the current user, optionally filtered.
 * Called by `useTrips` (backing `TripListPage`) on mount and whenever the name search box or
 * date-range filter changes.
 * @param {{name?: string, startDate?: string, endDate?: string}} [filters] - `name` is a
 *   substring match on trip name; `startDate`/`endDate` are ISO date strings ("YYYY-MM-DD").
 * @param {{signal?: AbortSignal}} [options] - pass an `AbortController`'s signal so the caller
 *   can cancel this request (used by `useTrips` to avoid updating state after unmount/refilter).
 * @returns {Promise<Array<object>>} Trip summaries: `{id, name, startDate, endDate,
 *   defaultCurrency, memberCount}`.
 */
export function listTrips({ name, startDate, endDate } = {}, { signal } = {}) {
  return axiosClient
    .get("/api/v1/trips", { params: { name, startDate, endDate }, signal })
    .then((res) => res.data);
}

/**
 * Fetches full details for one trip. Called by `TripDetailPage` on mount (route param `tripId`).
 * @param {string|number} tripId
 * @param {{signal?: AbortSignal}} [options]
 * @returns {Promise<object>} `{id, name, startDate, endDate, defaultCurrency, ...}`.
 */
export function getTrip(tripId, { signal } = {}) {
  return axiosClient.get(`/api/v1/trips/${tripId}`, { signal }).then((res) => res.data);
}

/**
 * Creates a new trip. Called by `CreateTripPage` on form submit; the current user is added
 * server-side as the first member automatically.
 * @param {{name: string, startDate: string, endDate: string, defaultCurrency: string}} trip
 * @returns {Promise<object>} The created trip (`TripResponse`), used to redirect to its detail page.
 */
export function createTrip({ name, startDate, endDate, defaultCurrency }) {
  return axiosClient
    .post("/api/v1/trips", { name, startDate, endDate, defaultCurrency })
    .then((res) => res.data);
}

/**
 * Lists a trip's members. Called by `TripDetailPage` on mount, and again after
 * `TripMemberPicker` successfully adds someone (`onMemberAdded`).
 * @param {string|number} tripId
 * @param {{signal?: AbortSignal}} [options]
 * @returns {Promise<Array<object>>} `{userId, displayName, ...}` per member.
 */
export function listTripMembers(tripId, { signal } = {}) {
  return axiosClient.get(`/api/v1/trips/${tripId}/members`, { signal }).then((res) => res.data);
}

/**
 * Adds a friend as a trip member. Called by `TripMemberPicker` when the user clicks "Thêm"
 * next to a friend search result. Server-side validates `friendUserId` is actually a friend
 * of the caller (400 otherwise).
 * @param {string|number} tripId
 * @param {string|number} friendUserId
 * @returns {Promise<object>} The created `TripMemberResponse`.
 */
export function addTripMember(tripId, friendUserId) {
  return axiosClient
    .post(`/api/v1/trips/${tripId}/members`, { friendUserId })
    .then((res) => res.data);
}

/**
 * Fetches the current debt-simplification result for a trip (who owes whom, minimal transaction
 * count). Called by `TripDetailPage` on mount to feed `SettlementSummary`, and re-fetched after
 * a new expense is created or a payment is confirmed.
 * @param {string|number} tripId
 * @param {{signal?: AbortSignal}} [options]
 * @returns {Promise<{currency: string, transactions: Array<object>}>}
 */
export function getSettlement(tripId, { signal } = {}) {
  return axiosClient.get(`/api/v1/trips/${tripId}/settlement`, { signal }).then((res) => res.data);
}

/**
 * Confirms a payment received by the current user (`SettlementSummary`'s "Đã nhận" /
 * "Xác nhận đã nhận tất cả" buttons). `fromUserId` omitted confirms every
 * debt currently owed to the current user in this trip. Only the creditor may confirm —
 * enforced server-side from the JWT, never from a client-supplied user id.
 * @param {string|number} tripId
 * @param {string|number} [fromUserId] - debtor to confirm; omit to confirm all debts owed to the caller.
 * @returns {Promise<{currency: string, transactions: Array<object>}>} The recomputed settlement
 *   (payments already confirmed are netted out of the balances before re-running the netting algorithm).
 */
export function confirmSettlementPayment(tripId, fromUserId) {
  return axiosClient
    .post(`/api/v1/trips/${tripId}/settlement/payments`, fromUserId ? { fromUserId } : {})
    .then((res) => res.data);
}

/**
 * Lists free-text notes attached to a trip. Called by `TripDetailPage` on mount to feed
 * `TripNoteList`, and again after `TripNoteForm` creates one or a note is deleted.
 * @param {string|number} tripId
 * @param {{signal?: AbortSignal}} [options]
 * @returns {Promise<Array<object>>} `{id, content, createdBy, createdAt}` per note.
 */
export function listTripNotes(tripId, { signal } = {}) {
  return axiosClient.get(`/api/v1/trips/${tripId}/notes`, { signal }).then((res) => res.data);
}

/**
 * Creates a trip note. Called by `TripNoteForm` on submit (any trip member may add one — no
 * ownership/permission model within a trip, per docs/CLAUDE.md §13).
 * @param {string|number} tripId
 * @param {string} content - free text, max 2000 chars server-side (e.g. a Google Photos link).
 * @returns {Promise<object>} The created note.
 */
export function createTripNote(tripId, content) {
  return axiosClient.post(`/api/v1/trips/${tripId}/notes`, { content }).then((res) => res.data);
}

/**
 * Deletes a trip note. Called by `TripNoteList`'s "Xóa" button — any member can delete any
 * note, not just their own (same no-ownership rule as create).
 * @param {string|number} tripId
 * @param {string|number} noteId
 * @returns {Promise<void>}
 */
export function deleteTripNote(tripId, noteId) {
  return axiosClient.delete(`/api/v1/trips/${tripId}/notes/${noteId}`);
}

/**
 * Downloads the expenses+settlement Excel export for a trip. Called by `TripDetailPage`'s
 * "Xuất Excel" button. Requires `responseType: "blob"` since the response is a binary `.xlsx`
 * file, not JSON — the caller turns the blob into a downloadable `<a>` link.
 * @param {string|number} tripId
 * @returns {Promise<{blob: Blob, filename: string}>}
 * @throws {Error} With a human-readable message decoded from the JSON error body (which arrives
 *   as a Blob too, since `responseType: "blob"` applies to error responses as well).
 */
export async function exportExpensesExcel(tripId) {
  try {
    const res = await axiosClient.get(`/api/v1/trips/${tripId}/expenses/export`, { responseType: "blob" });
    return { blob: res.data, filename: filenameFromDisposition(res.headers["content-disposition"]) };
  } catch (error) {
    // With responseType "blob", an error response body also arrives as a Blob (not parsed
    // JSON), so the usual extractErrorMessage(error.response.data.message) can't see it —
    // decode it here and surface a plain Error with the real backend message instead.
    throw new Error(await extractBlobErrorMessage(error));
  }
}

async function extractBlobErrorMessage(error) {
  const data = error.response?.data;
  if (data instanceof Blob && data.type.includes("json")) {
    try {
      const parsed = JSON.parse(await data.text());
      if (parsed.message) return parsed.message;
    } catch {
      // fall through to the generic message below
    }
  }
  return "Không thể xuất file Excel";
}

function filenameFromDisposition(disposition) {
  const match = disposition?.match(/filename="?([^"]+)"?/);
  return match ? match[1] : "chi-tieu-chuyen-di.xlsx";
}
