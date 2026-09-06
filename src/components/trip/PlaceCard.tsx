import React from "react";
import { Linking, StyleSheet } from "react-native";
import { Card, Chip, Text } from "react-native-paper";
import type { Place } from "../../api/placeApi";
import { formatDateTime } from "../../utils/dateFormatter";
import { useAppTheme } from "../../theme";

export default function PlaceCard({ place }: { place: Place }) {
  // Colours come from the theme rather than literals so the card stays readable in Night Mode —
  // the previous hardcoded blue link and #999 grey both disappeared against a dark surface.
  const { colors } = useAppTheme();

  return (
    <Card style={styles.card} onPress={() => Linking.openURL(place.googleMapsUrl)}>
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
