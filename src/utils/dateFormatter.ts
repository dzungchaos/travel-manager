/** Formats an ISO date/datetime string as a `vi-VN` locale date (`dd/mm/yyyy`), or `""` for a
 * falsy input — lets call sites pass optional fields directly without a guard. */
export function formatDate(value?: string | null): string {
  if (!value) return "";
  return new Date(value).toLocaleDateString("vi-VN");
}

/** Same as {@link formatDate} but includes the time of day — used wherever the time itself matters
 * (an expense's `spentAt`, a note's `createdAt`), not just the date. */
export function formatDateTime(value?: string | null): string {
  if (!value) return "";
  return new Date(value).toLocaleString("vi-VN");
}
