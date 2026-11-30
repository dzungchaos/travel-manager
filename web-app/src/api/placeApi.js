import axiosClient from "./axiosClient";

/**
 * Lists a trip's places (visited/planned), optionally filtered by creation time. Called by
 * `TripDetailPage`'s `loadPlaces` on mount, whenever `PlaceFilterBar`'s date range changes, and
 * again after a new expense links/creates a place (settlement and export both read places too).
 * @param {string|number} tripId
 * @param {{fromDate?: string, toDate?: string}} [filters] - filters on `createdAt` (ISO date-time).
 * @param {{signal?: AbortSignal}} [options]
 * @returns {Promise<Array<object>>} `{id, name, note, googleMapsUrl, createdFrom, createdAt}` per place.
 */
export function listPlaces(tripId, { fromDate, toDate } = {}, { signal } = {}) {
  return axiosClient
    .get(`/api/v1/trips/${tripId}/places`, { params: { fromDate, toDate }, signal })
    .then((res) => res.data);
}

/**
 * Creates a place manually (as opposed to being created inline from `ExpenseForm`). Called by
 * `PlaceForm` on submit.
 * @param {string|number} tripId
 * @param {{name: string, note?: string, googleMapsUrl: string}} place
 * @returns {Promise<object>} The created place, with `createdFrom: "MANUAL"`.
 */
export function createPlace(tripId, { name, note, googleMapsUrl }) {
  return axiosClient
    .post(`/api/v1/trips/${tripId}/places`, { name, note, googleMapsUrl })
    .then((res) => res.data);
}
