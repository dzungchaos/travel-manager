import axiosClient from "./axiosClient";

/** A saved place within a trip. `createdFrom` distinguishes a place added directly from
 * `PlaceFormScreen` ("MANUAL") from one created inline while filling out an expense
 * ("EXPENSE" — see `ExpenseFormScreen`'s "Gắn địa điểm" > "Tạo mới"). No lat/lng is stored —
 * `googleMapsUrl` is opened directly via `Linking.openURL` (see `PlaceCard`). */
export interface Place {
  id: number;
  tripId: number;
  name: string;
  note?: string;
  googleMapsUrl: string;
  createdFrom: "MANUAL" | "EXPENSE";
  createdAt: string;
}

/**
 * `GET /api/v1/trips/{tripId}/places` — lists a trip's places, optionally filtered by creation
 * date range. Called by `PlaceListScreen` (its own filter) and `ExpenseFormScreen`/
 * `ExpenseListScreen` (unfiltered, to populate the "gắn địa điểm" picker / resolve a place name
 * on an `ExpenseCard`).
 */
export function listPlaces(tripId: number, filter: { fromDate?: string; toDate?: string } = {}) {
  return axiosClient.get<Place[]>(`/api/v1/trips/${tripId}/places`, { params: filter }).then((res) => res.data);
}

/**
 * `POST /api/v1/trips/{tripId}/places` — creates a place manually. Called from
 * `PlaceFormScreen`'s submit handler. (The "create from expense" path instead sends `newPlace` as
 * part of `expenseApi.createExpense`'s body — trip-service creates the place server-side in that
 * case, this function is not involved.)
 */
export function createPlace(tripId: number, input: { name: string; note?: string; googleMapsUrl: string }) {
  return axiosClient.post<Place>(`/api/v1/trips/${tripId}/places`, input).then((res) => res.data);
}
