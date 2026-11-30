import React from "react";
import { StyleSheet, View } from "react-native";
import { ActivityIndicator, Text } from "react-native-paper";
import { MaterialCommunityIcons } from "@expo/vector-icons";
import { useAppTheme } from "../../../theme";
import { useFinance } from "../FinanceContext";

/**
 * Tells the user, without alarming them, whether their entries have reached the server yet.
 *
 * Being offline is a normal state for this feature rather than an error, so the bar stays quiet
 * (renders nothing) whenever everything is synced and online — it only appears when there is
 * something worth knowing.
 */
export default function SyncStatusBar() {
  const { isOnline, isSyncing, pendingCount } = useFinance();
  const { colors } = useAppTheme();

  if (isSyncing) {
    return (
      <View style={[styles.bar, { backgroundColor: colors.surfaceVariant }]}>
        <ActivityIndicator size={14} color={colors.onSurfaceVariant} />
        <Text variant="bodySmall" style={[styles.text, { color: colors.onSurfaceVariant }]}>
          Đang đồng bộ...
        </Text>
      </View>
    );
  }

  if (isOnline === false) {
    return (
      <View style={[styles.bar, { backgroundColor: colors.secondaryContainer }]}>
        <MaterialCommunityIcons name="cloud-off-outline" size={16} color={colors.onSecondaryContainer} />
        <Text variant="bodySmall" style={[styles.text, { color: colors.onSecondaryContainer }]}>
          Đang offline — dữ liệu lưu trên máy
          {pendingCount > 0 ? `, ${pendingCount} thay đổi chờ đồng bộ` : ""}
        </Text>
      </View>
    );
  }

  if (pendingCount > 0) {
    return (
      <View style={[styles.bar, { backgroundColor: colors.secondaryContainer }]}>
        <MaterialCommunityIcons name="cloud-upload-outline" size={16} color={colors.onSecondaryContainer} />
        <Text variant="bodySmall" style={[styles.text, { color: colors.onSecondaryContainer }]}>
          {pendingCount} thay đổi chờ đồng bộ
        </Text>
      </View>
    );
  }

  return null;
}

const styles = StyleSheet.create({
  bar: { flexDirection: "row", alignItems: "center", paddingHorizontal: 16, paddingVertical: 8, gap: 8 },
  text: { flex: 1 },
});
