import React, { useCallback, useEffect, useState } from "react";
import { FlatList, StyleSheet, View } from "react-native";
import { Button, Chip, List, Text } from "react-native-paper";
import EmptyState from "../../components/common/EmptyState";
import ErrorText from "../../components/common/ErrorText";
import { MaterialCommunityIcons } from "@expo/vector-icons";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { TripsStackParamList } from "../../navigation/types";
import * as tripApi from "../../api/tripApi";
import type { Settlement } from "../../api/tripApi";
import { formatCurrency } from "../../utils/currencyFormatter";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import { extractErrorMessage } from "../../utils/errorMessage";
import { useAuth } from "../../hooks/useAuth";

type Props = NativeStackScreenProps<TripsStackParamList, "Settlement">;

/**
 * Debt/settlement screen (`TripsStackParamList.Settlement`, opened from the "Công nợ" card on
 * `TripDetailScreen`). Shows the trip's minimal-transaction-count debt list from
 * `tripApi.getSettlement` (docs/ARCHITECTURE.md §8's netting algorithm), all converted to one
 * `settlement.currency`.
 *
 * **"Đã nhận" confirmation (added 2026-09-08):** for each transaction owed *to* the current user
 * (`item.toUserId === user?.id`), a "Đã nhận" button calls `tripApi.confirmSettlementPayment` for
 * just that `fromUserId`; when more than one person owes the current user, an additional "Xác nhận
 * đã nhận tất cả" button confirms all of them at once (omits `fromUserId`). Only the creditor sees
 * either button — enforced both here (UI) and server-side from the JWT (the API never accepts a
 * client-supplied `toUserId`). Each confirmation replaces `settlement` wholesale with the response,
 * which is a freshly recomputed result — not a local patch — because confirmed payments feed back
 * into the *net balance* step before re-running netting, so the from/to pairing can legitimately
 * change (see the design note in docs/ARCHITECTURE.md §8).
 */
export default function SettlementScreen({ route }: Props) {
  const { tripId } = route.params;
  const { user } = useAuth();
  const [settlement, setSettlement] = useState<Settlement | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [confirmingKey, setConfirmingKey] = useState<string | null>(null);

  const loadSettlement = useCallback(() => {
    return tripApi
      .getSettlement(tripId)
      .then(setSettlement)
      .catch((e) => setError(extractErrorMessage(e, "Không thể tải công nợ")));
  }, [tripId]);

  useEffect(() => {
    loadSettlement().finally(() => setLoading(false));
  }, [loadSettlement]);

  async function handleConfirm(key: string, fromUserId?: number) {
    setConfirmingKey(key);
    setError(null);
    try {
      const updated = await tripApi.confirmSettlementPayment(tripId, fromUserId);
      setSettlement(updated);
    } catch (e) {
      setError(extractErrorMessage(e, "Không thể xác nhận đã nhận tiền"));
    } finally {
      setConfirmingKey(null);
    }
  }

  if (loading) return <LoadingSpinner />;
  if (error && !settlement) return <ErrorText style={styles.errorBlock}>{error}</ErrorText>;
  if (!settlement || settlement.transactions.length === 0) {
    return <EmptyState message="Không có công nợ cần thanh toán" icon="check-circle-outline" />;
  }

  const owedToMe = settlement.transactions.filter((t) => t.toUserId === user?.id);

  return (
    <View style={styles.container}>
      <Text variant="bodyMedium" style={styles.subtitle}>
        Tất cả số tiền đã được quy đổi về <Chip compact>{settlement.currency}</Chip>
      </Text>
      {error ? <ErrorText style={styles.inlineError}>{error}</ErrorText> : null}
      {owedToMe.length > 1 ? (
        <Button
          mode="contained-tonal"
          style={styles.confirmAllButton}
          loading={confirmingKey === "all"}
          disabled={confirmingKey !== null}
          onPress={() => handleConfirm("all")}
        >
          Xác nhận đã nhận tất cả
        </Button>
      ) : null}
      <FlatList
        data={settlement.transactions}
        keyExtractor={(_, index) => String(index)}
        renderItem={({ item }) => {
          const key = String(item.fromUserId);
          return (
            <List.Item
              title={`${item.fromDisplayName} → ${item.toDisplayName}`}
              description={item.toUserId === user?.id ? "Bạn được nhận khoản này" : undefined}
              left={(props) => <MaterialCommunityIcons {...props} name="arrow-right-bold" size={24} />}
              right={() => (
                <View style={styles.rightColumn}>
                  <Text variant="bodyLarge" style={styles.amount}>
                    {formatCurrency(item.amount, settlement.currency)}
                  </Text>
                  {item.toUserId === user?.id ? (
                    <Button
                      compact
                      mode="text"
                      loading={confirmingKey === key}
                      disabled={confirmingKey !== null}
                      onPress={() => handleConfirm(key, item.fromUserId)}
                    >
                      Đã nhận
                    </Button>
                  ) : null}
                </View>
              )}
            />
          );
        }}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, padding: 16 },
  subtitle: { marginBottom: 12 },
  inlineError: { marginBottom: 12 },
  confirmAllButton: { marginBottom: 12 },
  rightColumn: { alignItems: "flex-end" },
  amount: { alignSelf: "flex-end", fontWeight: "600" },
  errorBlock: { marginTop: 32 },
});
