import React, { useEffect, useState } from "react";
import { FlatList, StyleSheet, View } from "react-native";
import { Button, FAB, Snackbar, Text } from "react-native-paper";
import EmptyState from "../../components/common/EmptyState";
import * as Sharing from "expo-sharing";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { TripsStackParamList } from "../../navigation/types";
import type { ExpenseCategory } from "../../api/expenseApi";
import * as tripApi from "../../api/tripApi";
import * as placeApi from "../../api/placeApi";
import type { TripMember } from "../../api/tripApi";
import type { Place } from "../../api/placeApi";
import { useExpenses } from "../../hooks/useExpenses";
import ExpenseCard from "../../components/trip/ExpenseCard";
import ExpenseFilterBar from "../../components/trip/ExpenseFilterBar";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<TripsStackParamList, "ExpenseList">;

/**
 * Expense list of a trip (`TripsStackParamList.ExpenseList`, opened from the "Chi tiêu" card on
 * `TripDetailScreen`). Filters by category and a spent-at date range (`useExpenses` hook), lets
 * the user jump to `ExpenseForm` to add one, and exports the trip's expenses + settlement to an
 * `.xlsx` file via `tripApi.exportExpensesExcel` + `expo-sharing` (RN has no browser-style
 * download — see mobile-app/CLAUDE.md).
 *
 * Reloads whenever the screen regains focus (`navigation.addListener("focus", reload)`), so an
 * expense added on `ExpenseForm` shows up immediately on return.
 */
export default function ExpenseListScreen({ route, navigation }: Props) {
  const { tripId, defaultCurrency } = route.params;
  const [category, setCategory] = useState<ExpenseCategory | undefined>(undefined);
  const [dateRange, setDateRange] = useState<[string | undefined, string | undefined]>([undefined, undefined]);
  const [members, setMembers] = useState<TripMember[]>([]);
  const [places, setPlaces] = useState<Place[]>([]);
  const [exporting, setExporting] = useState(false);
  const [snackbar, setSnackbar] = useState<string | null>(null);

  const { expenses, loading, reload } = useExpenses(tripId, {
    category,
    fromDate: dateRange[0],
    toDate: dateRange[1],
  });

  async function handleExportExcel() {
    setExporting(true);
    try {
      const fileUri = await tripApi.exportExpensesExcel(tripId);
      if (await Sharing.isAvailableAsync()) {
        await Sharing.shareAsync(fileUri, {
          mimeType: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
          dialogTitle: "Lưu file chi tiêu",
        });
      } else {
        setSnackbar(`Đã tải file về: ${fileUri}`);
      }
    } catch (e) {
      setSnackbar(extractErrorMessage(e, "Không thể xuất file Excel"));
    } finally {
      setExporting(false);
    }
  }

  useEffect(() => {
    // ExpenseCard needs both lists to resolve display names and place labels; a failure here just
    // shows a "Không thể tải..." snackbar and leaves the expense list itself usable (falls back to
    // `#userId`/no place name — see ExpenseCard) rather than the previous unguarded .then(), which
    // left an unhandled rejection and silently empty members/places on any network error.
    tripApi
      .listTripMembers(tripId)
      .then(setMembers)
      .catch((e) => setSnackbar(extractErrorMessage(e, "Không thể tải danh sách thành viên")));
    placeApi
      .listPlaces(tripId)
      .then(setPlaces)
      .catch((e) => setSnackbar(extractErrorMessage(e, "Không thể tải danh sách địa điểm")));
  }, [tripId]);

  useEffect(() => {
    const unsubscribe = navigation.addListener("focus", reload);
    return unsubscribe;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [navigation]);

  return (
    <View style={styles.container}>
      <ExpenseFilterBar
        category={category}
        onCategoryChange={setCategory}
        dateRange={dateRange}
        onDateRangeChange={setDateRange}
      />

      <Button icon="file-excel" onPress={handleExportExcel} loading={exporting} style={styles.exportButton}>
        Xuất Excel
      </Button>

      {loading ? (
        <LoadingSpinner />
      ) : (
        <FlatList
          data={expenses}
          keyExtractor={(item) => String(item.id)}
          ListEmptyComponent={<EmptyState message="Chưa có khoản chi nào" icon="receipt" />}
          renderItem={({ item }) => <ExpenseCard expense={item} members={members} places={places} />}
        />
      )}

      <FAB
        icon="plus"
        style={styles.fab}
        onPress={() => navigation.navigate("ExpenseForm", { tripId, defaultCurrency })}
        label="Thêm khoản chi"
      />

      <Snackbar visible={!!snackbar} onDismiss={() => setSnackbar(null)} duration={3000}>
        {snackbar}
      </Snackbar>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, padding: 16 },
  exportButton: { alignSelf: "flex-start", marginBottom: 8 },
  fab: { position: "absolute", right: 16, bottom: 16 },
});
