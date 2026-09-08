import axiosClient from "./axiosClient";

export function listTrips({ name, startDate, endDate } = {}) {
  return axiosClient
    .get("/api/v1/trips", { params: { name, startDate, endDate } })
    .then((res) => res.data);
}

export function getTrip(tripId) {
  return axiosClient.get(`/api/v1/trips/${tripId}`).then((res) => res.data);
}

export function createTrip({ name, startDate, endDate, defaultCurrency }) {
  return axiosClient
    .post("/api/v1/trips", { name, startDate, endDate, defaultCurrency })
    .then((res) => res.data);
}

export function listTripMembers(tripId) {
  return axiosClient.get(`/api/v1/trips/${tripId}/members`).then((res) => res.data);
}

export function addTripMember(tripId, friendUserId) {
  return axiosClient
    .post(`/api/v1/trips/${tripId}/members`, { friendUserId })
    .then((res) => res.data);
}

export function getSettlement(tripId) {
  return axiosClient.get(`/api/v1/trips/${tripId}/settlement`).then((res) => res.data);
}

/**
 * Confirms a payment received by the current user. `fromUserId` omitted confirms every
 * debt currently owed to the current user in this trip. Only the creditor may confirm —
 * enforced server-side from the JWT, never from a client-supplied user id.
 */
export function confirmSettlementPayment(tripId, fromUserId) {
  return axiosClient
    .post(`/api/v1/trips/${tripId}/settlement/payments`, fromUserId ? { fromUserId } : {})
    .then((res) => res.data);
}

export function listTripNotes(tripId) {
  return axiosClient.get(`/api/v1/trips/${tripId}/notes`).then((res) => res.data);
}

export function createTripNote(tripId, content) {
  return axiosClient.post(`/api/v1/trips/${tripId}/notes`, { content }).then((res) => res.data);
}

export function deleteTripNote(tripId, noteId) {
  return axiosClient.delete(`/api/v1/trips/${tripId}/notes/${noteId}`);
}

/** Downloads the expenses+settlement Excel export and returns { blob, filename }. */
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
