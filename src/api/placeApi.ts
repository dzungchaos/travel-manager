import axiosClient from "./axiosClient";

export interface Place {
  id: number;
  tripId: number;
  name: string;
  note?: string;
  googleMapsUrl: string;
  createdFrom: "MANUAL" | "EXPENSE";
  createdAt: string;
}

export function listPlaces(tripId: number, filter: { fromDate?: string; toDate?: string } = {}) {
  return axiosClient.get<Place[]>(`/api/v1/trips/${tripId}/places`, { params: filter }).then((res) => res.data);
}

export function createPlace(tripId: number, input: { name: string; note?: string; googleMapsUrl: string }) {
  return axiosClient.post<Place>(`/api/v1/trips/${tripId}/places`, input).then((res) => res.data);
}
