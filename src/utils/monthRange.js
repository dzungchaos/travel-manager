import dayjs from "dayjs";

// Month-boundary helper shared by the finance list and statistics tabs — computed in the
// browser's local timezone then converted to ISO instants, so "tháng 9" means the user's
// September (an entry made at 11pm on the 30th must not slip into October).

export function monthRange(offset) {
  const month = dayjs().add(offset, "month");
  return { from: month.startOf("month").toISOString(), to: month.endOf("month").toISOString() };
}

export function formatMonthLabel(offset) {
  const month = dayjs().add(offset, "month");
  const label = `Tháng ${month.month() + 1}/${month.year()}`;
  return offset === 0 ? `${label} (này)` : label;
}
