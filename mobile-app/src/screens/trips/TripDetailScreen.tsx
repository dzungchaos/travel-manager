import React, { useCallback, useEffect, useState } from "react";
import { ScrollView, StyleSheet, View } from "react-native";
import { Card, Chip, List, Snackbar, Text } from "react-native-paper";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { TripsStackParamList } from "../../navigation/types";
import * as tripApi from "../../api/tripApi";
import type { Trip, TripMember } from "../../api/tripApi";
import TripMemberPicker from "../../components/trip/TripMemberPicker";
import MutedText from "../../components/common/MutedText";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import { formatDate } from "../../utils/dateFormatter";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<TripsStackParamList, "TripDetail">;

/**
 * Trip hub screen (`TripsStackParamList.TripDetail`, opened by tapping a trip on `TripListScreen`
 * or immediately after creating one). Shows the trip's name/dates/currency, four navigation cards
 * to Expenses/Places/Settlement/Notes, and embeds `TripMemberPicker` for viewing/adding members
 * inline (no separate members screen).
 */
export default function TripDetailScreen({ route, navigation }: Props) {
  const { tripId } = route.params;
  const [trip, setTrip] = useState<Trip | null>(null);
  const [members, setMembers] = useState<TripMember[]>([]);
  const [loading, setLoading] = useState(true);
  const [snackbar, setSnackbar] = useState<string | null>(null);

  const loadMembers = useCallback(async () => {
    setMembers(await tripApi.listTripMembers(tripId));
  }, [tripId]);

  useEffect(() => {
    async function loadAll() {
      setLoading(true);
      try {
        const [tripData] = await Promise.all([tripApi.getTrip(tripId), loadMembers()]);
        setTrip(tripData);
      } catch (e) {
        setSnackbar(extractErrorMessage(e, "Không thể tải thông tin chuyến đi"));
      } finally {
        setLoading(false);
      }
    }
    loadAll();
  }, [tripId, loadMembers]);

  if (loading || !trip) return <LoadingSpinner />;

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <View style={styles.header}>
        <Text variant="titleLarge">{trip.name}</Text>
        <Chip>{trip.defaultCurrency}</Chip>
      </View>
      <MutedText variant="bodyMedium" style={styles.dates}>
        {formatDate(trip.startDate)} - {formatDate(trip.endDate)}
      </MutedText>

      <View style={styles.navCards}>
        <Card
          style={styles.navCard}
          onPress={() => navigation.navigate("ExpenseList", { tripId, defaultCurrency: trip.defaultCurrency })}
        >
          <Card.Title title="Chi tiêu" left={(props) => <List.Icon {...props} icon="cash-multiple" />} />
        </Card>
        <Card style={styles.navCard} onPress={() => navigation.navigate("PlaceList", { tripId })}>
          <Card.Title title="Địa điểm" left={(props) => <List.Icon {...props} icon="map-marker-outline" />} />
        </Card>
        <Card style={styles.navCard} onPress={() => navigation.navigate("Settlement", { tripId })}>
          <Card.Title title="Công nợ" left={(props) => <List.Icon {...props} icon="scale-balance" />} />
        </Card>
        <Card style={styles.navCard} onPress={() => navigation.navigate("TripNotes", { tripId })}>
          <Card.Title title="Ghi chú" left={(props) => <List.Icon {...props} icon="note-text-outline" />} />
        </Card>
      </View>

      <TripMemberPicker tripId={tripId} members={members} onMemberAdded={loadMembers} onError={setSnackbar} />

      <Snackbar visible={!!snackbar} onDismiss={() => setSnackbar(null)} duration={3000}>
        {snackbar}
      </Snackbar>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { padding: 16 },
  header: { flexDirection: "row", justifyContent: "space-between", alignItems: "center" },
  dates: { marginBottom: 16 },
  navCards: { gap: 8, marginBottom: 16 },
  navCard: { marginBottom: 4 },
});
