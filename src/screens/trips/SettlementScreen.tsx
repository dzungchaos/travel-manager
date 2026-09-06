import React, { useEffect, useState } from "react";
import { FlatList, StyleSheet, View } from "react-native";
import { Chip, List, Text } from "react-native-paper";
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

type Props = NativeStackScreenProps<TripsStackParamList, "Settlement">;

export default function SettlementScreen({ route }: Props) {
  const { tripId } = route.params;
  const [settlement, setSettlement] = useState<Settlement | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    tripApi
      .getSettlement(tripId)
      .then(setSettlement)
      .catch((e) => setError(extractErrorMessage(e, "Không thể tải công nợ")))
      .finally(() => setLoading(false));
  }, [tripId]);

  if (loading) return <LoadingSpinner />;
  if (error) return <ErrorText style={styles.errorBlock}>{error}</ErrorText>;
  if (!settlement || settlement.transactions.length === 0) {
    return <EmptyState message="Không có công nợ cần thanh toán" icon="check-circle-outline" />;
  }

  return (
    <View style={styles.container}>
      <Text variant="bodyMedium" style={styles.subtitle}>
        Tất cả số tiền đã được quy đổi về <Chip compact>{settlement.currency}</Chip>
      </Text>
      <FlatList
        data={settlement.transactions}
        keyExtractor={(_, index) => String(index)}
        renderItem={({ item }) => (
          <List.Item
            title={`${item.fromDisplayName} → ${item.toDisplayName}`}
            right={() => (
              <Text variant="bodyLarge" style={styles.amount}>
                {formatCurrency(item.amount, settlement.currency)}
              </Text>
            )}
            left={(props) => <MaterialCommunityIcons {...props} name="arrow-right-bold" size={24} />}
          />
        )}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, padding: 16 },
  subtitle: { marginBottom: 12 },
  amount: { alignSelf: "center", fontWeight: "600" },
  errorBlock: { marginTop: 32 },
});
