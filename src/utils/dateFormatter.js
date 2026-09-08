/**
 * Formats a date-only value in Vietnamese locale (e.g. "8/9/2026"). Used for trip start/end
 * dates (`TripListPage`, `TripDetailPage`).
 * @param {string|Date|null|undefined} value - any value `new Date()` accepts, or falsy.
 * @returns {string} `""` for a falsy `value`.
 */
export function formatDate(value) {
  if (!value) return "";
  const date = new Date(value);
  return date.toLocaleDateString("vi-VN");
}

/**
 * Formats a date-time value in Vietnamese locale (e.g. "8/9/2026, 14:30:00"). Used for expense
 * `spentAt`, place/note `createdAt`, and personal-finance transaction `occurredAt`.
 * @param {string|Date|null|undefined} value - any value `new Date()` accepts, or falsy.
 * @returns {string} `""` for a falsy `value`.
 */
export function formatDateTime(value) {
  if (!value) return "";
  const date = new Date(value);
  return date.toLocaleString("vi-VN");
}
