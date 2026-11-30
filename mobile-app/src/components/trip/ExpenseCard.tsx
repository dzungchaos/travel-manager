import React from "react";
import { StyleSheet } from "react-native";
import { Card, Chip, Text } from "react-native-paper";
import MutedText from "../common/MutedText";
import type { Expense } from "../../api/expenseApi";
import type { TripMember } from "../../api/tripApi";
import type { Place } from "../../api/placeApi";
import { formatCurrency } from "../../utils/currencyFormatter";
import { formatDateTime } from "../../utils/dateFormatter";
import { categoryLabel } from "../../utils/expenseCategories";

interface Props {
  expense: Expense;
  /** Trip members, used to resolve `paidBy`/split user ids to display names. Falls back to
   * `#userId` if a match isn't found (e.g. list still loading). */
  members: TripMember[];
  /** Trip places, used to resolve `expense.placeId` to a name when set. */
  places: Place[];
}

function memberName(members: TripMember[], userId: number) {
  return members.find((m) => m.userId === userId)?.displayName ?? `#${userId}`;
}

/**
 * One row of `ExpenseListScreen`'s list — title, category chip, amount + payer, spent-at time,
 * linked place (if any), and the per-member split breakdown. Purely presentational, no side
 * effects or navigation of its own.
 */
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
        <MutedText>
          {formatDateTime(expense.spentAt)}
        </MutedText>
        {place && (
          <MutedText>
            Địa điểm: {place.name}
          </MutedText>
        )}
        <MutedText>
          Chia: {expense.splits.map((s) => `${memberName(members, s.userId)} (${formatCurrency(s.amount, expense.currency)})`).join(", ")}
        </MutedText>
      </Card.Content>
    </Card>
  );
}

const styles = StyleSheet.create({
  card: { marginBottom: 8 },
  chip: { alignSelf: "flex-start", marginVertical: 4 },
});
