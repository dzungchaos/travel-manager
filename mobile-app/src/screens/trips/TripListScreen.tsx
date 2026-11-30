import React, { useState } from "react";
import { FlatList, StyleSheet, View } from "react-native";
import { Chip, FAB, List, Searchbar, Text } from "react-native-paper";
import EmptyState from "../../components/common/EmptyState";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { TripsStackParamList } from "../../navigation/types";
import { useTrips } from "../../hooks/useTrips";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import DateRangePicker from "../../components/common/DateRangePicker";
import { formatDate } from "../../utils/dateFormatter";

type Props = NativeStackScreenProps<TripsStackParamList, "TripList">;

/**
 * Trip list screen (`TripsStackParamList.TripList`), the "Chuyến đi" tab's landing screen and
 * initial route of `TripsNavigator`. Filters by name (live search box) and date range
 * (`DateRangePicker`) via `useTrips`, taps through to `TripDetailScreen`, and links to
 * `CreateTrip` via its FAB.
 */
export default function TripListScreen({ navigation }: Props) {
  const [name, setName] = useState("");
  const [dateRange, setDateRange] = useState<[string | undefined, string | undefined]>([undefined, undefined]);
  const { trips, loading } = useTrips({ name: name || undefined, startDate: dateRange[0], endDate: dateRange[1] });

  return (
    <View style={styles.flex}>
      <View style={styles.filters}>
        <Searchbar placeholder="Tìm theo tên chuyến đi" value={name} onChangeText={setName} style={styles.searchbar} />
        <DateRangePicker value={dateRange} onChange={setDateRange} />
      </View>

      {loading ? (
        <LoadingSpinner />
      ) : (
        <FlatList
          data={trips}
          keyExtractor={(item) => String(item.id)}
          ListEmptyComponent={<EmptyState message="Chưa có chuyến đi nào" icon="compass-outline" />}
          renderItem={({ item }) => (
            <List.Item
              title={item.name}
              description={`${formatDate(item.startDate)} - ${formatDate(item.endDate)} · ${item.memberCount} thành viên`}
              right={() => <Chip>{item.defaultCurrency}</Chip>}
              onPress={() => navigation.navigate("TripDetail", { tripId: item.id, tripName: item.name })}
            />
          )}
        />
      )}

      <FAB icon="plus" style={styles.fab} onPress={() => navigation.navigate("CreateTrip")} label="Tạo chuyến đi" />
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  filters: { padding: 16, gap: 8 },
  searchbar: { marginBottom: 8 },
  fab: { position: "absolute", right: 16, bottom: 16 },
});
