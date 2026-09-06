import React from "react";
import { StyleSheet, View } from "react-native";
import { Text } from "react-native-paper";
import { MaterialCommunityIcons } from "@expo/vector-icons";
import { useAppTheme } from "../../../theme";
import MutedText from "../../../components/common/MutedText";
import { formatCurrency } from "../../../utils/currencyFormatter";
import type { CategoryBreakdown } from "../types";

/**
 * Ranked proportional bars, one per category.
 *
 * Chosen over a pie/donut chart on purpose: bars stay readable with a dozen categories (a pie
 * turns into unlabelled slivers), they rank largest-first which is the question people actually
 * ask of their spending, and they need no charting dependency — plain Views do the whole job,
 * which keeps the APK smaller and avoids a native module to maintain.
 */
export default function CategoryBreakdownChart({ slices }: { slices: CategoryBreakdown[] }) {
  const { colors } = useAppTheme();

  // Scale bars against the largest slice rather than 100%, so the smaller categories are still
  // visible instead of collapsing to a hairline when one category dominates.
  const largest = Math.max(...slices.map((slice) => slice.total), 0);

  return (
    <View style={styles.container}>
      {slices.map((slice) => {
        const width = largest === 0 ? 0 : Math.max((slice.total / largest) * 100, 2);
        const barColor = slice.kind === "INCOME" ? colors.income : colors.primary;

        return (
          <View key={`${slice.kind}-${slice.currency}-${slice.categoryId ?? "none"}`} style={styles.row}>
            <View style={styles.labelRow}>
              <MaterialCommunityIcons
                name={(slice.icon as never) ?? "shape-outline"}
                size={18}
                color={colors.onSurfaceVariant}
              />
              <Text variant="bodyMedium" style={styles.name} numberOfLines={1}>
                {slice.categoryName}
              </Text>
              <Text variant="bodyMedium">{formatCurrency(slice.total, slice.currency)}</Text>
            </View>

            <View style={[styles.track, { backgroundColor: colors.surfaceVariant }]}>
              <View style={[styles.fill, { width: `${width}%`, backgroundColor: barColor }]} />
            </View>

            <MutedText variant="bodySmall">{slice.percentage}%</MutedText>
          </View>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { paddingHorizontal: 16 },
  row: { marginBottom: 16 },
  labelRow: { flexDirection: "row", alignItems: "center", gap: 8, marginBottom: 6 },
  name: { flex: 1 },
  track: { height: 10, borderRadius: 5, overflow: "hidden" },
  fill: { height: "100%", borderRadius: 5 },
});
