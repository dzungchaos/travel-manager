import axiosClient from "./axiosClient";

export function listPlaces(tripId, { fromDate, toDate } = {}) {
  return axiosClient
    .get(`/api/v1/trips/${tripId}/places`, { params: { fromDate, toDate } })
    .then((res) => res.data);
}

export function createPlace(tripId, { name, note, googleMapsUrl }) {
  return axiosClient
    .post(`/api/v1/trips/${tripId}/places`, { name, note, googleMapsUrl })
    .then((res) => res.data);
}
