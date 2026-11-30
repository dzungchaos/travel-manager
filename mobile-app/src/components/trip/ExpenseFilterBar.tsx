import React from "react";
import { ScrollView, StyleSheet, View } from "react-native";
import { Chip } from "react-native-paper";
import DateRangePicker from "../common/DateRangePicker";
import { EXPENSE_CATEGORIES } from "../../utils/expenseCategories";
import type { ExpenseCategory } from "../../api/expenseApi";

interface Props {
  /** Selected category, or `undefined` for "Tất cả" (all categories). */
  category: ExpenseCategory | undefined;
  onCategoryChange: (category: ExpenseCategory | undefined) => void;
  /** Spent-at range, forwarded to `DateRangePicker`. */
  dateRange: [string | undefined, string | undefined];
  onDateRangeChange: (range: [string | undefined, string | undefined]) => void;
}

/**
 * Filter controls at the top of `ExpenseListScreen`: a horizontally-scrolling row of category
 * chips plus a spent-at date range. Purely controlled — holds no state of its own, just relays
 * user taps to the parent, which feeds them into `useExpenses`'s filter.
 */
export default function ExpenseFilterBar({ category, onCategoryChange, dateRange, onDateRangeChange }: Props) {
  return (
    <View style={styles.container}>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} style={styles.chips}>
        <Chip selected={!category} onPress={() => onCategoryChange(undefined)} style={styles.chip}>
          Tất cả
        </Chip>
        {EXPENSE_CATEGORIES.map((c) => (
          <Chip key={c.value} selected={category === c.value} onPress={() => onCategoryChange(c.value)} style={styles.chip}>
            {c.label}
          </Chip>
        ))}
      </ScrollView>
      <DateRangePicker value={dateRange} onChange={onDateRangeChange} showTime />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { marginBottom: 12, gap: 8 },
  chips: { flexDirection: "row" },
  chip: { marginRight: 8 },
});
