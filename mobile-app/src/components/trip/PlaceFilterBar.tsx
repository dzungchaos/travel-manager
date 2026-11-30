import React from "react";
import { View } from "react-native";
import DateRangePicker from "../common/DateRangePicker";

interface Props {
  /** Creation-time range, forwarded to `DateRangePicker`. */
  dateRange: [string | undefined, string | undefined];
  onDateRangeChange: (range: [string | undefined, string | undefined]) => void;
}

/** Date-range filter at the top of `PlaceListScreen`. Thin controlled wrapper around
 * `DateRangePicker` — kept as its own component to mirror `ExpenseFilterBar`'s shape even though
 * places have only the one filter dimension. */
export default function PlaceFilterBar({ dateRange, onDateRangeChange }: Props) {
  return (
    <View style={{ marginBottom: 12 }}>
      <DateRangePicker value={dateRange} onChange={onDateRangeChange} showTime />
    </View>
  );
}
