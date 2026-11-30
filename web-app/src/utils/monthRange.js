import dayjs from "dayjs";

// Month-boundary helper shared by the finance list and statistics tabs — computed in the
// browser's local timezone then converted to ISO instants, so "tháng 9" means the user's
// September (an entry made at 11pm on the 30th must not slip into October).

/**
 * Computes the ISO-instant boundaries of a calendar month relative to now, in the browser's
 * local timezone. Used by `FinancePage` to build the `from`/`to` params for
 * `useFinanceTransactions`/`useFinanceSummary` as the user pages between months.
 * @param {number} offset - months from the current month; 0 = this month, -1 = last month, etc.
 * @returns {{from: string, to: string}} ISO date-time strings for the month's start/end instants.
 */
export function monthRange(offset) {
  const month = dayjs().add(offset, "month");
  return { from: month.startOf("month").toISOString(), to: month.endOf("month").toISOString() };
}

/**
 * Formats a month offset as a Vietnamese label (e.g. "Tháng 9/2026 (này)" for the current month,
 * "Tháng 8/2026" otherwise). Used by `FinancePage`'s month-navigation header.
 * @param {number} offset - same meaning as `monthRange`'s `offset`.
 * @returns {string}
 */
export function formatMonthLabel(offset) {
  const month = dayjs().add(offset, "month");
  const label = `Tháng ${month.month() + 1}/${month.year()}`;
  return offset === 0 ? `${label} (này)` : label;
}
