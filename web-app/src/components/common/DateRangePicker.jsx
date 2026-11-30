import { DatePicker } from "antd";
import dayjs from "dayjs";

const { RangePicker } = DatePicker;

/**
 * Date-range filter/input used across the app wherever a "from/to" range is picked: trip search
 * (`TripListPage`), expense/place filters (`ExpenseFilterBar`, `PlaceFilterBar`), and the expense
 * "spent at" (via a plain `DatePicker` elsewhere, not this component). Wraps antd's `RangePicker`,
 * translating between its `dayjs` value pair and the plain ISO-string pair the rest of the app's
 * state/API calls use, so callers never touch `dayjs` directly.
 * @param {object} props
 * @param {[string|undefined, string|undefined]|undefined} props.value - `[fromDate, toDate]` as
 *   ISO strings (date-only `"YYYY-MM-DD"` when `showTime` is false, full date-time otherwise), or
 *   `undefined`/an all-`undefined` pair for "no range selected".
 * @param {(value: [string|undefined, string|undefined]) => void} props.onChange - called with the
 *   same shape, or `[undefined, undefined]` when the user clears the picker.
 * @param {boolean} [props.showTime=false] - when true, includes a time picker and emits full
 *   ISO date-times instead of date-only strings.
 * @param {object} [props.style] - merged over the default `{ width: "100%" }`.
 */
export default function DateRangePicker({ value, onChange, showTime = false, style }) {
  const dayjsValue = value?.[0] || value?.[1]
    ? [value[0] ? dayjs(value[0]) : null, value[1] ? dayjs(value[1]) : null]
    : null;

  function handleChange(dates) {
    if (!dates) {
      onChange?.([undefined, undefined]);
      return;
    }
    const format = showTime ? undefined : "YYYY-MM-DD";
    onChange?.([
      dates[0] ? (format ? dates[0].format(format) : dates[0].toISOString()) : undefined,
      dates[1] ? (format ? dates[1].format(format) : dates[1].toISOString()) : undefined,
    ]);
  }

  return (
    <RangePicker
      value={dayjsValue}
      onChange={handleChange}
      showTime={showTime}
      style={{ width: "100%", ...style }}
    />
  );
}
