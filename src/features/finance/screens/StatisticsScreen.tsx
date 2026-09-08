import React, { useCallback, useMemo, useState } from "react";
import { ScrollView, StyleSheet, View } from "react-native";
import { Card, SegmentedButtons, Text } from "react-native-paper";
import { useFocusEffect } from "@react-navigation/native";
import { useFinance } from "../FinanceContext";
import { summarise } from "../financeSummary";
import { monthRange, formatMonthLabel } from "../dateRange";
import CategoryBreakdownChart from "../components/CategoryBreakdownChart";
import EmptyState from "../../../components/common/EmptyState";
import MutedText from "../../../components/common/MutedText";
import SyncStatusBar from "../components/SyncStatusBar";
import { useAppTheme } from "../../../theme";
import { formatCurrency } from "../../../utils/currencyFormatter";
import type { TransactionKind } from "../types";

/**
 * Statistics screen (`FinanceStackParamList.Statistics`, opened from the chart-donut icon in
 * `TransactionListScreen`'s header). Per-currency income/expense/net totals plus a ranked
 * category breakdown (`CategoryBreakdownChart`) for one month at a time (month navigated via the
 * ‹ › arrows, future months disabled). Computed locally with `summarise()` from the same
 * `useFinance()` rows `TransactionListScreen` shows — deliberately not calling finance-service's
 * equivalent `/summary` endpoint, so the two screens can never disagree and both work offline
 * (docs/ARCHITECTURE.md §16.3 — the web client, not being offline-first, does call the server one).
 */
export default function StatisticsScreen() {
  const { transactions, categories, reload } = useFinance();
  const { colors } = useAppTheme();
  const [kind, setKind] = useState<TransactionKind>("EXPENSE");
  const [monthOffset, setMonthOffset] = useState(0);

  const range = useMemo(() => monthRange(monthOffset), [monthOffset]);

  useFocusEffect(
    useCallback(() => {
      void reload({ from: range.from, to: range.to });
    }, [reload, range.from, range.to])
  );

  // Computed from the same local rows the list screen shows, so the two can never disagree.
  const summary = useMemo(() => summarise(transactions, categories), [transactions, categories]);
  const slices = useMemo(
    () => summary.byCategory.filter((entry) => entry.kind === kind),
    [summary.byCategory, kind]
  );

  return (
    <ScrollView style={styles.flex} contentContainerStyle={styles.content}>
      <SyncStatusBar />

      <View style={styles.monthRow}>
        <Text variant="labelLarge" onPress={() => setMonthOffset((v) => v - 1)} style={styles.arrow}>
          ‹
        </Text>
        <Text variant="titleMedium">{formatMonthLabel(monthOffset)}</Text>
        <Text
          variant="labelLarge"
          onPress={() => setMonthOffset((v) => Math.min(0, v + 1))}
          style={[styles.arrow, { opacity: monthOffset >= 0 ? 0.3 : 1 }]}
        >
          ›
        </Text>
      </View>

      {summary.totals.map((total) => (
        <Card key={total.currency} style={styles.card}>
          <Card.Content>
            <MutedText variant="bodySmall">{total.currency}</MutedText>
            <View style={styles.totalsRow}>
              <Metric label="Thu" value={formatCurrency(total.income, total.currency)} color={colors.income} />
              <Metric label="Chi" value={formatCurrency(total.expense, total.currency)} color={colors.expense} />
              <Metric
                label="Còn lại"
                value={formatCurrency(total.net, total.currency)}
                color={total.net >= 0 ? colors.income : colors.expense}
              />
            </View>
          </Card.Content>
        </Card>
      ))}

      <SegmentedButtons
        value={kind}
        onValueChange={(value) => setKind(value as TransactionKind)}
        style={styles.filter}
        buttons={[
          { value: "EXPENSE", label: "Chi tiêu" },
          { value: "INCOME", label: "Thu nhập" },
        ]}
      />

      {slices.length === 0 ? (
        <EmptyState message="Chưa có dữ liệu để thống kê trong tháng này" icon="chart-donut" />
      ) : (
        <CategoryBreakdownChart slices={slices} />
      )}
    </ScrollView>
  );
}

function Metric({ label, value, color }: { label: string; value: string; color: string }) {
  return (
    <View style={styles.metric}>
      <MutedText variant="bodySmall">{label}</MutedText>
      <Text variant="titleSmall" style={{ color }} numberOfLines={1}>
        {value}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  content: { paddingBottom: 32 },
  monthRow: { flexDirection: "row", alignItems: "center", justifyContent: "center", gap: 24, paddingVertical: 12 },
  arrow: { fontSize: 24, paddingHorizontal: 8 },
  card: { marginHorizontal: 12, marginBottom: 12 },
  totalsRow: { flexDirection: "row", justifyContent: "space-between", gap: 8, marginTop: 4 },
  metric: { flex: 1, alignItems: "center" },
  filter: { marginHorizontal: 12, marginBottom: 12 },
});
