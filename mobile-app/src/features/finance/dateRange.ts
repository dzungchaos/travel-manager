/**
 * Month-boundary helpers for the finance screens.
 *
 * Boundaries are computed in the device's local timezone and then converted to ISO instants,
 * because "tháng 9" means the user's September — an entry made at 11pm on the 30th belongs to
 * September even though it is already October in UTC.
 */

export interface DateRange {
  /** Inclusive ISO instant. */
  from: string;
  /** Inclusive ISO instant. */
  to: string;
}

/** `offset` is relative to the current month: 0 = this month, -1 = last month. */
export function monthRange(offset: number): DateRange {
  const now = new Date();
  const start = new Date(now.getFullYear(), now.getMonth() + offset, 1, 0, 0, 0, 0);
  // Day 0 of the following month is the last day of this one, which sidesteps every
  // 28/29/30/31-day special case.
  const end = new Date(now.getFullYear(), now.getMonth() + offset + 1, 0, 23, 59, 59, 999);
  return { from: start.toISOString(), to: end.toISOString() };
}

/** Vietnamese label for the month at `offset` (same meaning as {@link monthRange}'s parameter),
 * e.g. "Tháng 9/2026 (này)" for the current month, "Tháng 8/2026" for last month. Used by the
 * month-navigation header on `TransactionListScreen` and `StatisticsScreen`. */
export function formatMonthLabel(offset: number): string {
  const now = new Date();
  const month = new Date(now.getFullYear(), now.getMonth() + offset, 1);
  const label = `Tháng ${month.getMonth() + 1}/${month.getFullYear()}`;
  return offset === 0 ? `${label} (này)` : label;
}
