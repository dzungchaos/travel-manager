import React from "react";
import { StyleSheet, View } from "react-native";
import { Card, Text, TouchableRipple } from "react-native-paper";
import { MaterialCommunityIcons } from "@expo/vector-icons";
import { useAppTheme } from "../../../theme";
import { formatCurrency } from "../../../utils/currencyFormatter";
import { formatDateTime } from "../../../utils/dateFormatter";
import MutedText from "../../../components/common/MutedText";
import type { FinanceCategory, FinanceTransaction } from "../types";

interface TransactionCardProps {
  transaction: FinanceTransaction;
  /** Resolved from `transaction.categoryId` by the caller (a `Map` lookup, not a per-card fetch);
   * omitted/undefined renders "Chưa phân loại". */
  category?: FinanceCategory;
  /** Tap handler — `TransactionListScreen` navigates to `TransactionForm` with this row's id to
   * edit it. */
  onPress?: () => void;
}

/**
 * One row of `TransactionListScreen`'s list — category icon/name, note, timestamp, signed amount
 * (green for income, red for expense — this app's one deliberate use of colour-as-meaning, see the
 * comment below), and a small cloud-upload glyph while `transaction.pendingSync` is true (not yet
 * confirmed synced to the server).
 */
export default function TransactionCard({ transaction, category, onPress }: TransactionCardProps) {
  const { colors } = useAppTheme();
  const isIncome = transaction.kind === "INCOME";
  // Green for money in, red for money out — the one place this app uses colour to carry meaning
  // rather than decoration, so both shades are tuned per theme in the palette.
  const amountColor = isIncome ? colors.income : colors.expense;

  return (
    <Card style={styles.card}>
      <TouchableRipple onPress={onPress} borderless style={styles.ripple}>
        <View style={styles.row}>
          <View style={[styles.iconCircle, { backgroundColor: colors.surfaceVariant }]}>
            <MaterialCommunityIcons
              name={(category?.icon as never) ?? (isIncome ? "cash-plus" : "cash-minus")}
              size={22}
              color={colors.onSurfaceVariant}
            />
          </View>

          <View style={styles.details}>
            <Text variant="titleSmall" numberOfLines={1}>
              {category?.name ?? "Chưa phân loại"}
            </Text>
            {transaction.note ? (
              <MutedText variant="bodySmall" style={styles.note}>
                {transaction.note}
              </MutedText>
            ) : null}
            <MutedText variant="bodySmall">{formatDateTime(transaction.occurredAt)}</MutedText>
          </View>

          <View style={styles.amountColumn}>
            <Text variant="titleSmall" style={{ color: amountColor }}>
              {isIncome ? "+" : "−"}
              {formatCurrency(transaction.amount, transaction.currency)}
            </Text>
            {/* A small marker beats a modal: the user can see at a glance that this entry is
                still only on the phone, without being interrupted while adding the next one. */}
            {transaction.pendingSync ? (
              <MaterialCommunityIcons name="cloud-upload-outline" size={14} color={colors.offline} />
            ) : null}
          </View>
        </View>
      </TouchableRipple>
    </Card>
  );
}

const styles = StyleSheet.create({
  card: { marginHorizontal: 12, marginBottom: 8 },
  ripple: { borderRadius: 12 },
  row: { flexDirection: "row", alignItems: "center", padding: 12, gap: 12 },
  iconCircle: { width: 40, height: 40, borderRadius: 20, alignItems: "center", justifyContent: "center" },
  details: { flex: 1 },
  note: { marginTop: 2 },
  amountColumn: { alignItems: "flex-end", gap: 4 },
});
