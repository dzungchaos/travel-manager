import axiosClient from "./axiosClient";

// Plain CRUD + summary endpoints — web-app has no offline requirement (unlike mobile-app), so it
// talks to finance-service directly instead of going through POST /sync (which exists specifically
// for offline-first clients that need push/pull + last-write-wins conflict resolution).

export function listCategories() {
  return axiosClient.get("/api/v1/finance/categories").then((res) => res.data);
}

export function createCategory(category) {
  return axiosClient.post("/api/v1/finance/categories", category).then((res) => res.data);
}

export function updateCategory(id, category) {
  return axiosClient.put(`/api/v1/finance/categories/${id}`, category).then((res) => res.data);
}

export function deleteCategory(id) {
  return axiosClient.delete(`/api/v1/finance/categories/${id}`);
}

export function listTransactions({ from, to, kind, categoryId } = {}) {
  return axiosClient
    .get("/api/v1/finance/transactions", { params: { from, to, kind, categoryId } })
    .then((res) => res.data);
}

export function createTransaction(transaction) {
  return axiosClient.post("/api/v1/finance/transactions", transaction).then((res) => res.data);
}

export function updateTransaction(id, transaction) {
  return axiosClient.put(`/api/v1/finance/transactions/${id}`, transaction).then((res) => res.data);
}

export function deleteTransaction(id) {
  return axiosClient.delete(`/api/v1/finance/transactions/${id}`);
}

export function getSummary({ from, to } = {}) {
  return axiosClient.get("/api/v1/finance/summary", { params: { from, to } }).then((res) => res.data);
}
