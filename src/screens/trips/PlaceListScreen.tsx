import React, { useCallback, useEffect, useState } from "react";
import { FlatList, StyleSheet, View } from "react-native";
import { FAB, Text } from "react-native-paper";
import EmptyState from "../../components/common/EmptyState";
import ErrorText from "../../components/common/ErrorText";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { TripsStackParamList } from "../../navigation/types";
import * as placeApi from "../../api/placeApi";
import type { Place } from "../../api/placeApi";
import PlaceCard from "../../components/trip/PlaceCard";
import PlaceFilterBar from "../../components/trip/PlaceFilterBar";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<TripsStackParamList, "PlaceList">;

/**
 * Places tab of a trip (`TripsStackParamList.PlaceList`, opened from the "Địa điểm" card on
 * `TripDetailScreen`). Lists places filtered by a creation-time date range, and links to
 * `PlaceForm` for adding a new one manually (places can also be created inline from the expense
 * form — see `ExpenseFormScreen`). Reloads on every filter change and whenever the screen regains
 * focus (e.g. returning from `PlaceForm` after adding an entry).
 */
export default function PlaceListScreen({ route, navigation }: Props) {
  const { tripId } = route.params;
  const [dateRange, setDateRange] = useState<[string | undefined, string | undefined]>([undefined, undefined]);
  const [places, setPlaces] = useState<Place[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setPlaces(await placeApi.listPlaces(tripId, { fromDate: dateRange[0], toDate: dateRange[1] }));
    } catch (e) {
      // Without this catch, a failed request left `loading` stuck at true forever (the spinner
      // never went away) since setLoading(false) below was unreachable — reported during the
      // Part-1 coding-principles audit, 2026-09-08.
      setError(extractErrorMessage(e, "Không thể tải danh sách địa điểm"));
    } finally {
      setLoading(false);
    }
  }, [tripId, dateRange]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    const unsubscribe = navigation.addListener("focus", load);
    return unsubscribe;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [navigation]);

  return (
    <View style={styles.container}>
      <PlaceFilterBar dateRange={dateRange} onDateRangeChange={setDateRange} />

      {loading ? (
        <LoadingSpinner />
      ) : error ? (
        <ErrorText>{error}</ErrorText>
      ) : (
        <FlatList
          data={places}
          keyExtractor={(item) => String(item.id)}
          ListEmptyComponent={<EmptyState message="Chưa có địa điểm nào" icon="map-marker-outline" />}
          renderItem={({ item }) => <PlaceCard place={item} />}
        />
      )}

      <FAB icon="plus" style={styles.fab} onPress={() => navigation.navigate("PlaceForm", { tripId })} label="Thêm địa điểm" />
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, padding: 16 },
  fab: { position: "absolute", right: 16, bottom: 16 },
});
