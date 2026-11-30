import React from "react";
import type { StyleProp, TextStyle } from "react-native";
import { Text } from "react-native-paper";
import { useAppTheme } from "../../theme";

interface MutedTextProps {
  children: React.ReactNode;
  /** Defaults to bodySmall — the size most of these de-emphasised labels already used. */
  variant?: React.ComponentProps<typeof Text>["variant"];
  style?: StyleProp<TextStyle>;
}

/**
 * Secondary/de-emphasised text (timestamps, hints, subtitles). Centralises what used to be
 * scattered `color: "#666"` / `color: "#999"` literals — fixed greys that were nearly invisible
 * against the dark surface once Night Mode existed.
 */
export default function MutedText({ children, variant = "bodySmall", style }: MutedTextProps) {
  const { colors } = useAppTheme();
  return (
    <Text variant={variant} style={[{ color: colors.onSurfaceVariant }, style]}>
      {children}
    </Text>
  );
}
