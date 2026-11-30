import React, { useState } from "react";
import { Platform, View } from "react-native";
import { Button } from "react-native-paper";
import DateTimePicker, {
  DateTimePickerAndroid,
  DateTimePickerEvent,
} from "@react-native-community/datetimepicker";

interface Props {
  /** `[from, to]` as ISO strings (date-only when `showTime` is false), either end `undefined` for
   * "not set". Also (ab)used as a single date/time field by passing the same value/setter for both
   * slots — see `ExpenseFormScreen`'s `spentAt` picker and `CreateTripScreen`'s date-only usage. */
  value: [string | undefined, string | undefined];
  onChange: (value: [string | undefined, string | undefined]) => void;
  /** Whether to also pick a time of day (chains a time dialog after the date dialog on Android —
   * see the Android-specific comment below); defaults to date-only. */
  showTime?: boolean;
}

/**
 * Two side-by-side "Từ"/"Đến" buttons that open a native date (and optionally time) picker.
 * Used by every screen with a date filter or a date field: `TripListScreen`, `CreateTripScreen`,
 * `ExpenseFilterBar`, `PlaceFilterBar`, and `ExpenseFormScreen`'s `spentAt`.
 *
 * Side effect: on Android, opens the OS date/time dialog imperatively via `DateTimePickerAndroid`;
 * on iOS, mounts the declarative `<DateTimePicker>` only while a picker is open. See the platform
 * branch below for why these two paths differ (`mode="datetime"` is iOS-only).
 */
export default function DateRangePicker({ value, onChange, showTime = false }: Props) {
  // Only used on iOS — Android drives its dialogs imperatively below, never mounts this.
  const [iosPickerTarget, setIosPickerTarget] = useState<"from" | "to" | null>(null);

  function label(v?: string) {
    if (!v) return "Chọn";
    const date = new Date(v);
    return showTime ? date.toLocaleString("vi-VN") : date.toLocaleDateString("vi-VN");
  }

  function commit(target: "from" | "to", date: Date) {
    const iso = showTime ? date.toISOString() : date.toISOString().slice(0, 10);
    const next: [string | undefined, string | undefined] = [value[0], value[1]];
    if (target === "from") {
      next[0] = iso;
    } else {
      next[1] = iso;
    }
    onChange(next);
  }

  function openPicker(target: "from" | "to") {
    const current = new Date(value[target === "from" ? 0 : 1] ?? Date.now());

    if (Platform.OS === "android") {
      // `mode="datetime"` is iOS-only (the library's own docs say so explicitly) — on Android
      // it isn't a real native mode and rendering the declarative <DateTimePicker> with it froze
      // the app solid (blank grey screen, no back gesture, force-kill required — reported
      // 2026-09-09). Android has no combined date+time dialog at all; the fix is what the
      // library's README itself recommends for Android regardless of mode: drive it imperatively
      // via DateTimePickerAndroid.open(), chaining a time dialog after the date one when a time
      // is wanted, instead of asking for a "datetime" mode that doesn't exist on this platform.
      DateTimePickerAndroid.open({
        value: current,
        mode: "date",
        onValueChange: (_event, selectedDate) => {
          if (!showTime) {
            commit(target, selectedDate);
            return;
          }
          DateTimePickerAndroid.open({
            value: selectedDate,
            mode: "time",
            onValueChange: (_timeEvent, selectedTime) => {
              const combined = new Date(selectedDate);
              combined.setHours(selectedTime.getHours(), selectedTime.getMinutes());
              commit(target, combined);
            },
          });
        },
      });
      return;
    }

    setIosPickerTarget(target);
  }

  function handleIosChange(event: DateTimePickerEvent, selectedDate?: Date) {
    const target = iosPickerTarget;
    setIosPickerTarget(null);
    if (event.type === "dismissed" || !selectedDate || !target) return;
    commit(target, selectedDate);
  }

  return (
    <View style={{ flexDirection: "row", gap: 8 }}>
      <Button mode="outlined" onPress={() => openPicker("from")} style={{ flex: 1 }}>
        Từ: {label(value[0])}
      </Button>
      <Button mode="outlined" onPress={() => openPicker("to")} style={{ flex: 1 }}>
        Đến: {label(value[1])}
      </Button>
      {Platform.OS !== "android" && iosPickerTarget && (
        <DateTimePicker
          value={new Date(value[iosPickerTarget === "from" ? 0 : 1] ?? Date.now())}
          mode={showTime ? "datetime" : "date"}
          onChange={handleIosChange}
        />
      )}
    </View>
  );
}
