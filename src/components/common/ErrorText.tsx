import React from "react";
import { StyleSheet, type StyleProp, type TextStyle } from "react-native";
import { Text } from "react-native-paper";
import { useAppTheme } from "../../theme";

interface ErrorTextProps {
  /** Renders nothing when falsy, so call sites can pass state directly without a guard. */
  children?: string | null;
  style?: StyleProp<TextStyle>;
  testID?: string;
}

/**
 * The one way this app shows an inline error message. Replaces the identical
 * `{error && <Text style={{ color: "#d32f2f" }}>…</Text>}` block that had been copy-pasted into
 * nine screens — which meant nine places to fix when the colour needed to follow the theme
 * (that hardcoded red is unreadable on the dark surface introduced with Night Mode).
 */
export default function ErrorText({ children, style, testID }: ErrorTextProps) {
  const { colors } = useAppTheme();

  if (!children) {
    return null;
  }

  return (
    <Text variant="bodyMedium" style={[styles.base, { color: colors.error }, style]} testID={testID}>
      {children}
    </Text>
  );
}

const styles = StyleSheet.create({
  base: { marginBottom: 12, textAlign: "center" },
});
