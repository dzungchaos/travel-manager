import axiosClient from "./axiosClient";

/**
 * Lists a trip's expenses, optionally filtered. Called by `useExpenses` (backing the "Chi tiêu"
 * tab of `TripDetailPage`) on mount and whenever the category/date-range filter bar changes.
 * @param {string|number} tripId
 * @param {{category?: string, fromDate?: string, toDate?: string}} [filters] - `category` is one
 *   of `EXPENSE_CATEGORIES` values; `fromDate`/`toDate` filter on `spentAt` (ISO date-time).
 * @param {{signal?: AbortSignal}} [options] - pass an `AbortController`'s signal so `useExpenses`
 *   can cancel this request on unmount/refilter instead of updating state late.
 * @returns {Promise<Array<object>>} Expenses with `splits[]`, `category`, `paidBy`, `spentAt`, `placeId`.
 */
export function listExpenses(tripId, { category, fromDate, toDate } = {}, { signal } = {}) {
  return axiosClient
    .get(`/api/v1/trips/${tripId}/expenses`, { params: { category, fromDate, toDate }, signal })
    .then((res) => res.data);
}

/**
 * Creates an expense in a trip. Called by `ExpenseForm` on submit — the user action that
 * triggers it is filling in the expense form (title/amount/payer/split) and clicking "Thêm
 * khoản chi". `category` may be omitted to let the backend auto-suggest one from the title;
 * `splits`/`participantUserIds` are mutually exclusive (custom vs. equal split); `placeId`/
 * `newPlace` optionally link or create a `Place`.
 * @param {string|number} tripId
 * @param {object} expense - `{title, amount, currency, category?, paidBy, splits?,
 *   participantUserIds?, spentAt?, placeId?, newPlace?}`.
 * @returns {Promise<object>} The created `ExpenseResponse`.
 */
export function createExpense(tripId, expense) {
  return axiosClient
    .post(`/api/v1/trips/${tripId}/expenses`, expense)
    .then((res) => res.data);
}
