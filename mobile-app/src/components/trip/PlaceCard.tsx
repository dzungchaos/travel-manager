import React from "react";
import { Alert, Linking, StyleSheet } from "react-native";
import { Card, Chip, Text } from "react-native-paper";
import type { Place } from "../../api/placeApi";
import { formatDateTime } from "../../utils/dateFormatter";
import { useAppTheme } from "../../theme";

/**
 * One row of `PlaceListScreen`'s list — name, note, "Thủ công"/"Từ khoản chi" origin chip, and
 * creation time. Tapping the whole card opens `place.googleMapsUrl` via `Linking.openURL` (side
 * effect), falling back to an `Alert` if the URL can't be handled (e.g. malformed).
 */
export default function PlaceCard({ place }: { place: Place }) {
  // Colours come from the theme rather than literals so the card stays readable in Night Mode —
  // the previous hardcoded blue link and #999 grey both disappeared against a dark surface.
  const { colors } = useAppTheme();

  // Nothing validates googleMapsUrl is actually a URL when a place is saved, so a typo/plain
  // address here throws (no app can handle the intent) — Linking.openURL rejects rather than
  // failing silently, and an unhandled rejection would otherwise mean the tap visibly does
  // nothing with no explanation.
  async function handleOpen() {
    try {
      await Linking.openURL(place.googleMapsUrl);
    } catch {
      Alert.alert("Không thể mở địa điểm", "Đường dẫn Google Maps này không hợp lệ.");
    }
  }

  return (
    <Card style={styles.card} onPress={handleOpen}>
      <Card.Content>
        <Text variant="titleMedium" style={[styles.link, { color: colors.primary }]}>
          {place.name}
        </Text>
        {place.note ? <Text variant="bodyMedium">{place.note}</Text> : null}
        <Chip style={styles.chip}>{place.createdFrom === "EXPENSE" ? "Từ khoản chi" : "Thủ công"}</Chip>
        <Text variant="bodySmall" style={{ color: colors.onSurfaceVariant }}>
          {formatDateTime(place.createdAt)}
        </Text>
      </Card.Content>
    </Card>
  );
}

const styles = StyleSheet.create({
  card: { marginBottom: 8 },
  link: { textDecorationLine: "underline" },
  chip: { alignSelf: "flex-start", marginVertical: 4 },
});
