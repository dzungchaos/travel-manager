import React, { useCallback, useMemo, useState } from "react";
import { FlatList, RefreshControl, StyleSheet, View } from "react-native";
import { FAB, SegmentedButtons, Text } from "react-native-paper";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import { useFocusEffect } from "@react-navigation/native";
import type { FinanceStackParamList } from "../../../navigation/types";
import { useFinance } from "../FinanceContext";
import { summarise } from "../financeSummary";
import { monthRange, formatMonthLabel } from "../dateRange";
import TransactionCard from "../components/TransactionCard";
import SyncStatusBar from "../components/SyncStatusBar";
import EmptyState from "../../../components/common/EmptyState";
import LoadingSpinner from "../../../components/common/LoadingSpinner";
import MutedText from "../../../components/common/MutedText";
import { useAppTheme } from "../../../theme";
import { formatCurrency } from "../../../utils/currencyFormatter";

type Props = NativeStackScreenProps<FinanceStackParamList, "TransactionList">;

type KindFilter = "ALL" | "INCOME" | "EXPENSE";

/**
 * Personal-finance landing screen (`FinanceStackParamList.TransactionList`, the "Chi tiêu" tab's
 * root). Shows one month at a time (‹ › navigation, future months disabled) with per-currency
 * totals in the header, a Thu/Chi/Tất cả filter, and the transaction list itself — all read
 * straight from `useFinance()`'s in-memory state, which mirrors local SQLite. `SyncStatusBar` at
 * the top surfaces offline/pending/syncing state without blocking anything below it.
 *
 * Reloads on focus (`useFocusEffect`) so returning from `TransactionForm` shows the new/edited
 * entry immediately, and pull-to-refresh triggers `requestSync()` directly (a manual sync request,
 * not a local reload — the local data is already current).
 */
export default function TransactionListScreen({ navigation }: Props) {
  const { transactions, categories, isLoading, requestSync, reload } = useFinance();
  const { colors } = useAppTheme();
  const [kindFilter, setKindFilter] = useState<KindFilter>("ALL");
  const [monthOffset, setMonthOffset] = useState(0);

  const range = useMemo(() => monthRange(monthOffset), [monthOffset]);

  // Re-read local storage whenever this screen regains focus — an entry added on the form screen
  // must appear here immediately, without waiting for a sync.
  useFocusEffect(
    useCallback(() => {
      void reload({ from: range.from, to: range.to });
    }, [reload, range.from, range.to])
  );

  const visible = useMemo(
    () => (kindFilter === "ALL" ? transactions : transactions.filter((t) => t.kind === kindFilter)),
    [transactions, kindFilter]
  );

  // Totals reflect the whole month, not the current kind filter — switching to "Chi" should not
  // make the income figure vanish from the header.
  const summary = useMemo(() => summarise(transactions, categories), [transactions, categories]);
  const categoryById = useMemo(() => new Map(categories.map((c) => [c.id, c])), [categories]);

  if (isLoading) {
    return <LoadingSpinner />;
  }

  return (
    <View style={styles.flex}>
      <SyncStatusBar />

      <View style={[styles.header, { backgroundColor: colors.primaryContainer }]}>
        <View style={styles.monthRow}>
          <Text
            variant="labelLarge"
            onPress={() => setMonthOffset((value) => value - 1)}
            style={[styles.monthArrow, { color: colors.onPrimaryContainer }]}
          >
            ‹
          </Text>
          <Text variant="titleMedium" style={{ color: colors.onPrimaryContainer }}>
            {formatMonthLabel(monthOffset)}
          </Text>
          <Text
            variant="labelLarge"
            onPress={() => setMonthOffset((value) => Math.min(0, value + 1))}
            style={[styles.monthArrow, { color: colors.onPrimaryContainer, opacity: monthOffset >= 0 ? 0.3 : 1 }]}
          >
            ›
          </Text>
        </View>

        {summary.totals.length === 0 ? (
          <MutedText style={styles.headerEmpty}>Chưa có giao dịch trong tháng này</MutedText>
        ) : (
          summary.totals.map((total) => (
            <View key={total.currency} style={styles.totalsRow}>
              <TotalCell label="Thu" value={formatCurrency(total.income, total.currency)} color={colors.income} />
              <TotalCell label="Chi" value={formatCurrency(total.expense, total.currency)} color={colors.expense} />
              <TotalCell
                label="Còn lại"
                value={formatCurrency(total.net, total.currency)}
                color={total.net >= 0 ? colors.income : colors.expense}
              />
            </View>
          ))
        )}
      </View>

      <SegmentedButtons
        value={kindFilter}
        onValueChange={(value) => setKindFilter(value as KindFilter)}
        style={styles.filter}
        buttons={[
          { value: "ALL", label: "Tất cả" },
          { value: "EXPENSE", label: "Chi" },
          { value: "INCOME", label: "Thu" },
        ]}
      />

      <FlatList
        data={visible}
        keyExtractor={(item) => item.id}
        contentContainerStyle={styles.listContent}
        refreshControl={<RefreshControl refreshing={false} onRefresh={() => void requestSync()} />}
        ListEmptyComponent={
          <EmptyState message="Chưa có giao dịch nào trong tháng này" icon="cash-remove" />
        }
        renderItem={({ item }) => (
          <TransactionCard
            transaction={item}
            category={item.categoryId ? categoryById.get(item.categoryId) : undefined}
            onPress={() => navigation.navigate("TransactionForm", { transactionId: item.id })}
          />
        )}
      />

      <FAB
        icon="plus"
        label="Thêm"
        style={styles.fab}
        onPress={() => navigation.navigate("TransactionForm", {})}
      />
    </View>
  );
}

function TotalCell({ label, value, color }: { label: string; value: string; color: string }) {
  return (
    <View style={styles.totalCell}>
      <MutedText variant="bodySmall">{label}</MutedText>
      <Text variant="titleSmall" style={{ color }} numberOfLines={1}>
        {value}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  header: { paddingHorizontal: 16, paddingVertical: 12 },
  monthRow: { flexDirection: "row", alignItems: "center", justifyContent: "center", gap: 24, marginBottom: 8 },
  monthArrow: { fontSize: 24, paddingHorizontal: 8 },
  headerEmpty: { textAlign: "center", paddingVertical: 8 },
  totalsRow: { flexDirection: "row", justifyContent: "space-between", gap: 8 },
  totalCell: { flex: 1, alignItems: "center" },
  filter: { margin: 12 },
  listContent: { paddingBottom: 88 },
  fab: { position: "absolute", right: 16, bottom: 16 },
});
