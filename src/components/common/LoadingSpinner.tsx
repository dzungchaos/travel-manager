import React from "react";
import { View } from "react-native";
import { ActivityIndicator } from "react-native-paper";

/**
 * Full-space centred spinner, used as the "loading" branch of nearly every screen that fetches
 * data on mount (e.g. `TripDetailScreen`, `ExpenseListScreen`, `SettlementScreen`) and by
 * `AppNavigator` while the auth bootstrap silent-refresh is in flight.
 */
export default function LoadingSpinner() {
  return (
    <View style={{ flex: 1, justifyContent: "center", alignItems: "center", padding: 32 }}>
      <ActivityIndicator size="large" />
    </View>
  );
}
