import React from "react";
import { TextInput } from "react-native-paper";

interface Props {
  /** Current amount, or `undefined` for an empty field. */
  value: number | undefined;
  /** Fires on every keystroke with the parsed number, or `undefined` if the field is empty or the
   * text doesn't parse as a number (so callers never receive `NaN`). */
  onChange: (value: number | undefined) => void;
  /** Field label, e.g. "Số tiền". */
  label: string;
}

/**
 * Plain numeric-keyboard text input for money amounts, used on every screen that takes an amount
 * (`ExpenseFormScreen`, `TransactionFormScreen`). Kept simple (no live thousand-separator
 * formatting like web-app's CurrencyInput) since React Native's TextInput doesn't support the same
 * caret-preserving formatter trick without a lot of extra ceremony; not worth it for this app's
 * scale. Accepts both `,` and `.` as the decimal separator.
 */
export default function CurrencyInput({ value, onChange, label }: Props) {
  return (
    <TextInput
      mode="outlined"
      label={label}
      keyboardType="decimal-pad"
      value={value === undefined ? "" : String(value)}
      onChangeText={(text) => {
        const normalized = text.replace(",", ".");
        const parsed = normalized === "" ? undefined : Number(normalized);
        onChange(Number.isNaN(parsed) ? undefined : parsed);
      }}
    />
  );
}
