import React from "react";
import { StyleSheet } from "react-native";
import { Card, Chip, Text } from "react-native-paper";
import type { Expense } from "../../api/expenseApi";
import type { TripMember } from "../../api/tripApi";
import type { Place } from "../../api/placeApi";
import { formatCurrency } from "../../utils/currencyFormatter";
import { formatDateTime } from "../../utils/dateFormatter";
import { categoryLabel } from "../../utils/expenseCategories";

interface Props {
  expense: Expense;
  members: TripMember[];
  places: Place[];
}

function memberName(members: TripMember[], userId: number) {
  return members.find((m) => m.userId === userId)?.displayName ?? `#${userId}`;
}

export default function ExpenseCard({ expense, members, places }: Props) {
  const place = expense.placeId ? places.find((p) => p.id === expense.placeId) : undefined;

  return (
    <Card style={styles.card}>
      <Card.Content>
        <Text variant="titleMedium">{expense.title}</Text>
        <Chip style={styles.chip}>{categoryLabel(expense.category)}</Chip>
        <Text variant="bodyMedium">
          {formatCurrency(expense.amount, expense.currency)} · {memberName(members, expense.paidBy)} đã trả
        </Text>
        <Text variant="bodySmall" style={styles.muted}>
          {formatDateTime(expense.spentAt)}
        </Text>
        {place && (
          <Text variant="bodySmall" style={styles.muted}>
            Địa điểm: {place.name}
          </Text>
        )}
        <Text variant="bodySmall" style={styles.muted}>
          Chia: {expense.splits.map((s) => `${memberName(members, s.userId)} (${formatCurrency(s.amount, expense.currency)})`).join(", ")}
        </Text>
      </Card.Content>
    </Card>
  );
}

const styles = StyleSheet.create({
  card: { marginBottom: 8 },
  chip: { alignSelf: "flex-start", marginVertical: 4 },
  muted: { color: "#999" },
});
