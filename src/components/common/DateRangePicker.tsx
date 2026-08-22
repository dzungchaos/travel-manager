import React, { useState } from "react";
import { View } from "react-native";
import { Button } from "react-native-paper";
import DateTimePicker, { DateTimePickerEvent } from "@react-native-community/datetimepicker";

interface Props {
  value: [string | undefined, string | undefined];
  onChange: (value: [string | undefined, string | undefined]) => void;
  showTime?: boolean;
}

export default function DateRangePicker({ value, onChange, showTime = false }: Props) {
  const [pickerTarget, setPickerTarget] = useState<"from" | "to" | null>(null);

  function label(v?: string) {
    if (!v) return "Chọn";
    const date = new Date(v);
    return showTime ? date.toLocaleString("vi-VN") : date.toLocaleDateString("vi-VN");
  }

  function handlePick(event: DateTimePickerEvent, selectedDate?: Date) {
    const target = pickerTarget;
    setPickerTarget(null);
    if (event.type === "dismissed" || !selectedDate || !target) return;

    const iso = showTime ? selectedDate.toISOString() : selectedDate.toISOString().slice(0, 10);
    const next: [string | undefined, string | undefined] = [value[0], value[1]];
    if (target === "from") {
      next[0] = iso;
    } else {
      next[1] = iso;
    }
    onChange(next);
  }

  return (
    <View style={{ flexDirection: "row", gap: 8 }}>
      <Button mode="outlined" onPress={() => setPickerTarget("from")} style={{ flex: 1 }}>
        Từ: {label(value[0])}
      </Button>
      <Button mode="outlined" onPress={() => setPickerTarget("to")} style={{ flex: 1 }}>
        Đến: {label(value[1])}
      </Button>
      {pickerTarget && (
        <DateTimePicker
          value={new Date(value[pickerTarget === "from" ? 0 : 1] ?? Date.now())}
          mode={showTime ? "datetime" : "date"}
          onChange={handlePick}
        />
      )}
    </View>
  );
}
