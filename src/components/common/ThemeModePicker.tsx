import React, { useMemo } from "react";
import { StyleSheet, View } from "react-native";
import { SegmentedButtons, Text } from "react-native-paper";
import { useThemeContext, type ThemeMode } from "../../context/ThemeContext";

/** Static so the array identity is stable across renders (SegmentedButtons re-renders otherwise). */
const OPTIONS: ReadonlyArray<{ value: ThemeMode; label: string; icon: string }> = [
  { value: "system", label: "Hệ thống", icon: "theme-light-dark" },
  { value: "light", label: "Sáng", icon: "white-balance-sunny" },
  { value: "dark", label: "Tối", icon: "weather-night" },
];

/**
 * Night Mode switch. Self-contained (reads and writes the theme through ThemeContext), so it can
 * be dropped into any screen — currently Profile — without that screen knowing how theming works.
 */
export default function ThemeModePicker() {
  const { mode, setMode } = useThemeContext();
  const buttons = useMemo(() => OPTIONS.map(({ value, label, icon }) => ({ value, label, icon })), []);

  return (
    <View style={styles.container}>
      <Text variant="titleSmall" style={styles.title}>
        Giao diện
      </Text>
      <SegmentedButtons value={mode} onValueChange={(value) => setMode(value as ThemeMode)} buttons={buttons} />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { marginBottom: 20 },
  title: { marginBottom: 8 },
});
