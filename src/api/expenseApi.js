import axiosClient from "./axiosClient";

export function listExpenses(tripId, { category, fromDate, toDate } = {}) {
  return axiosClient
    .get(`/api/v1/trips/${tripId}/expenses`, { params: { category, fromDate, toDate } })
    .then((res) => res.data);
}

export function createExpense(tripId, expense) {
  return axiosClient
    .post(`/api/v1/trips/${tripId}/expenses`, expense)
    .then((res) => res.data);
}
