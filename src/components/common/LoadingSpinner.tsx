import React from "react";
import { View } from "react-native";
import { ActivityIndicator } from "react-native-paper";

export default function LoadingSpinner() {
  return (
    <View style={{ flex: 1, justifyContent: "center", alignItems: "center", padding: 32 }}>
      <ActivityIndicator size="large" />
    </View>
  );
}
