import axiosClient from "./axiosClient";

// Plain CRUD + summary endpoints — web-app has no offline requirement (unlike mobile-app), so it
// talks to finance-service directly instead of going through POST /sync (which exists specifically
// for offline-first clients that need push/pull + last-write-wins conflict resolution).

/**
 * Lists the current user's personal-finance categories (both INCOME and EXPENSE kinds). Called
 * by `useFinanceCategories` (backing `FinancePage`'s filter bar, transaction form, and
 * `CategoryManagerDrawer`) on mount.
 * @param {{signal?: AbortSignal}} [options] - pass an `AbortController`'s signal so the caller
 *   can cancel this request on unmount.
 * @returns {Promise<Array<object>>} `{id, name, kind, icon}` per category.
 */
export function listCategories({ signal } = {}) {
  return axiosClient.get("/api/v1/finance/categories", { signal }).then((res) => res.data);
}

/**
 * Creates a personal-finance category. Called by `CategoryManagerDrawer`'s "Thêm" form.
 * @param {{name: string, kind: "INCOME"|"EXPENSE", icon: string|null}} category
 * @returns {Promise<object>} The created category.
 */
export function createCategory(category) {
  return axiosClient.post("/api/v1/finance/categories", category).then((res) => res.data);
}

/**
 * Updates a personal-finance category's name (kind/icon are resubmitted unchanged by the
 * caller — `CategoryManagerDrawer` has no UI to change either). Called by
 * `CategoryManagerDrawer`'s "Lưu" form when editing an existing category.
 * @param {string|number} id
 * @param {{name: string, kind: string, icon: string|null}} category
 * @returns {Promise<object>} The updated category.
 */
export function updateCategory(id, category) {
  return axiosClient.put(`/api/v1/finance/categories/${id}`, category).then((res) => res.data);
}

/**
 * Deletes a personal-finance category. Called by `CategoryManagerDrawer`'s "Xoá" confirm.
 * Existing transactions keep pointing at the deleted id and still render its old name in past
 * reports (docs/ARCHITECTURE.md §16.2) — only the category disappears from pickers.
 * @param {string|number} id
 * @returns {Promise<void>}
 */
export function deleteCategory(id) {
  return axiosClient.delete(`/api/v1/finance/categories/${id}`);
}

/**
 * Lists the current user's personal-finance transactions, optionally filtered. Called by
 * `useFinanceTransactions` (backing `FinancePage`'s "Giao dịch" tab) on mount and whenever the
 * month, kind filter, or category filter changes.
 * @param {{from?: string, to?: string, kind?: "INCOME"|"EXPENSE", categoryId?: string|number}} [filters]
 *   - `from`/`to` are ISO instants bounding `occurredAt` (typically one calendar month).
 * @param {{signal?: AbortSignal}} [options] - pass an `AbortController`'s signal so
 *   `useFinanceTransactions` can cancel this request on unmount/refilter.
 * @returns {Promise<Array<object>>} `{id, kind, amount, currency, categoryId, occurredAt, note}` per transaction.
 */
export function listTransactions({ from, to, kind, categoryId } = {}, { signal } = {}) {
  return axiosClient
    .get("/api/v1/finance/transactions", { params: { from, to, kind, categoryId }, signal })
    .then((res) => res.data);
}

/**
 * Creates a personal-finance transaction. Called by `TransactionFormModal` on submit when
 * creating (not editing).
 * @param {object} transaction - `{kind, amount, currency, categoryId?, occurredAt, note?}`.
 * @returns {Promise<object>} The created transaction.
 */
export function createTransaction(transaction) {
  return axiosClient.post("/api/v1/finance/transactions", transaction).then((res) => res.data);
}

/**
 * Updates an existing personal-finance transaction. Called by `TransactionFormModal` on submit
 * when editing (`transaction` prop was non-null).
 * @param {string|number} id
 * @param {object} transaction - same shape as `createTransaction`.
 * @returns {Promise<object>} The updated transaction.
 */
export function updateTransaction(id, transaction) {
  return axiosClient.put(`/api/v1/finance/transactions/${id}`, transaction).then((res) => res.data);
}

/**
 * Deletes a personal-finance transaction. Called by `TransactionTable`'s row "Xoá" confirm.
 * @param {string|number} id
 * @returns {Promise<void>}
 */
export function deleteTransaction(id) {
  return axiosClient.delete(`/api/v1/finance/transactions/${id}`);
}

/**
 * Fetches server-aggregated income/expense totals and per-category breakdown for a date range.
 * Called by `useFinanceSummary` (backing `FinancePage`'s totals row and "Thống kê" tab) on mount
 * and whenever the selected month changes. Web calls this instead of aggregating the transaction
 * list client-side like mobile-app does (mobile must, to work offline) — see
 * docs/ARCHITECTURE.md §16.3.
 * @param {{from?: string, to?: string}} [range] - ISO instants bounding `occurredAt`.
 * @param {{signal?: AbortSignal}} [options]
 * @returns {Promise<{totals: Array<object>, byCategory: Array<object>}>} `totals` grouped by
 *   currency (`{currency, income, expense, net}`); `byCategory` grouped by kind+currency+category
 *   (`{kind, currency, categoryId, categoryName, total, percentage}`).
 */
export function getSummary({ from, to } = {}, { signal } = {}) {
  return axiosClient.get("/api/v1/finance/summary", { params: { from, to }, signal }).then((res) => res.data);
}
