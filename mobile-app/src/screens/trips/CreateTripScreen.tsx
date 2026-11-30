import React, { useState } from "react";
import { ScrollView, StyleSheet, View } from "react-native";
import { Button, Chip, Text, TextInput } from "react-native-paper";
import ErrorText from "../../components/common/ErrorText";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { TripsStackParamList } from "../../navigation/types";
import * as tripApi from "../../api/tripApi";
import DateRangePicker from "../../components/common/DateRangePicker";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<TripsStackParamList, "CreateTrip">;

const CURRENCIES = ["VND", "USD", "EUR", "THB", "JPY", "KRW", "SGD"];

/**
 * Trip-creation form (`TripsStackParamList.CreateTrip`, opened from `TripListScreen`'s FAB).
 * Defaults the date range to today through 3 days out and currency to VND. On submit, calls
 * `tripApi.createTrip` (the server adds the caller as the first member automatically) and
 * `navigation.replace`s straight into that trip's `TripDetailScreen` — `replace`, not `navigate`,
 * so the back gesture returns to the trip list rather than back to this now-submitted form.
 */
export default function CreateTripScreen({ navigation }: Props) {
  const [name, setName] = useState("");
  const today = new Date();
  const inThreeDays = new Date(Date.now() + 3 * 24 * 60 * 60 * 1000);
  const [dateRange, setDateRange] = useState<[string | undefined, string | undefined]>([
    today.toISOString().slice(0, 10),
    inThreeDays.toISOString().slice(0, 10),
  ]);
  const [currency, setCurrency] = useState("VND");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit() {
    setError(null);
    if (!name || !dateRange[0] || !dateRange[1]) {
      setError("Vui lòng nhập đủ tên chuyến đi và thời gian");
      return;
    }
    setSubmitting(true);
    try {
      const trip = await tripApi.createTrip({
        name,
        startDate: dateRange[0],
        endDate: dateRange[1],
        defaultCurrency: currency,
      });
      navigation.replace("TripDetail", { tripId: trip.id, tripName: trip.name });
    } catch (e) {
      setError(extractErrorMessage(e, "Không thể tạo chuyến đi"));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <TextInput mode="outlined" label="Tên chuyến đi" value={name} onChangeText={setName} style={styles.input} />

      <Text variant="bodyMedium" style={styles.label}>
        Thời gian
      </Text>
      <DateRangePicker value={dateRange} onChange={setDateRange} />

      <Text variant="bodyMedium" style={styles.label}>
        Đơn vị tiền tệ mặc định
      </Text>
      <View style={styles.currencyRow}>
        {CURRENCIES.map((c) => (
          <Chip key={c} selected={currency === c} onPress={() => setCurrency(c)} style={styles.chip}>
            {c}
          </Chip>
        ))}
      </View>

      <ErrorText>{error}</ErrorText>

      <Button mode="contained" onPress={handleSubmit} loading={submitting} style={styles.submit}>
        Tạo chuyến đi
      </Button>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { padding: 16 },
  input: { marginBottom: 12 },
  label: { marginBottom: 8, marginTop: 8 },
  currencyRow: { flexDirection: "row", flexWrap: "wrap", gap: 8, marginBottom: 16 },
  chip: { marginRight: 4, marginBottom: 4 },
  submit: { marginTop: 8 },
});
