import React from "react";
import { Linking, StyleSheet } from "react-native";
import { Card, Chip, Text } from "react-native-paper";
import type { Place } from "../../api/placeApi";
import { formatDateTime } from "../../utils/dateFormatter";

export default function PlaceCard({ place }: { place: Place }) {
  return (
    <Card style={styles.card} onPress={() => Linking.openURL(place.googleMapsUrl)}>
      <Card.Content>
        <Text variant="titleMedium" style={styles.link}>
          {place.name}
        </Text>
        {place.note ? <Text variant="bodyMedium">{place.note}</Text> : null}
        <Chip style={styles.chip}>{place.createdFrom === "EXPENSE" ? "Từ khoản chi" : "Thủ công"}</Chip>
        <Text variant="bodySmall" style={styles.muted}>
          {formatDateTime(place.createdAt)}
        </Text>
      </Card.Content>
    </Card>
  );
}

const styles = StyleSheet.create({
  card: { marginBottom: 8 },
  link: { color: "#1a73e8", textDecorationLine: "underline" },
  chip: { alignSelf: "flex-start", marginVertical: 4 },
  muted: { color: "#999" },
});
