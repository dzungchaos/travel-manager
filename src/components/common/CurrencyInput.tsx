import React from "react";
import { TextInput } from "react-native-paper";

interface Props {
  value: number | undefined;
  onChange: (value: number | undefined) => void;
  label: string;
}

// Plain numeric-keyboard text input for money amounts — kept simple (no live
// thousand-separator formatting like web-app's CurrencyInput) since React
// Native's TextInput doesn't support the same caret-preserving formatter trick
// without a lot of extra ceremony; not worth it for this app's scale.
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
