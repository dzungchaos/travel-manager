import React from "react";
import { View } from "react-native";
import DateRangePicker from "../common/DateRangePicker";

interface Props {
  dateRange: [string | undefined, string | undefined];
  onDateRangeChange: (range: [string | undefined, string | undefined]) => void;
}

export default function PlaceFilterBar({ dateRange, onDateRangeChange }: Props) {
  return (
    <View style={{ marginBottom: 12 }}>
      <DateRangePicker value={dateRange} onChange={onDateRangeChange} showTime />
    </View>
  );
}
