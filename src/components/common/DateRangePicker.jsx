import { DatePicker } from "antd";
import dayjs from "dayjs";

const { RangePicker } = DatePicker;

/**
 * value: [fromDate, toDate] as ISO strings (date-only "YYYY-MM-DD" or full date-time
 * depending on `showTime`), or undefined.
 * onChange: called with the same shape, or [undefined, undefined] when cleared.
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
