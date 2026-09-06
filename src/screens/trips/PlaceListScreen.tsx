import React, { useCallback, useEffect, useState } from "react";
import { FlatList, StyleSheet, View } from "react-native";
import { FAB, Text } from "react-native-paper";
import EmptyState from "../../components/common/EmptyState";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { TripsStackParamList } from "../../navigation/types";
import * as placeApi from "../../api/placeApi";
import type { Place } from "../../api/placeApi";
import PlaceCard from "../../components/trip/PlaceCard";
import PlaceFilterBar from "../../components/trip/PlaceFilterBar";
import LoadingSpinner from "../../components/common/LoadingSpinner";

type Props = NativeStackScreenProps<TripsStackParamList, "PlaceList">;

export default function PlaceListScreen({ route, navigation }: Props) {
  const { tripId } = route.params;
  const [dateRange, setDateRange] = useState<[string | undefined, string | undefined]>([undefined, undefined]);
  const [places, setPlaces] = useState<Place[]>([]);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    setPlaces(await placeApi.listPlaces(tripId, { fromDate: dateRange[0], toDate: dateRange[1] }));
    setLoading(false);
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
