import React from "react";
import { StyleSheet, View } from "react-native";
import { MaterialCommunityIcons } from "@expo/vector-icons";
import { useAppTheme } from "../../theme";
import MutedText from "./MutedText";

interface EmptyStateProps {
  message: string;
  /** Any @expo/vector-icons MaterialCommunityIcons name; omit for a text-only state. */
  icon?: React.ComponentProps<typeof MaterialCommunityIcons>["name"];
}

/**
 * The "nothing here yet" placeholder shown by every list screen. Replaces six copies of the same
 * grey centred `<Text>` — besides the duplication, each copy hardcoded a grey that failed in
 * Night Mode. The optional icon makes empty screens feel deliberate rather than broken.
 */
export default function EmptyState({ message, icon }: EmptyStateProps) {
  const { colors } = useAppTheme();

  return (
    <View style={styles.container}>
      {icon ? <MaterialCommunityIcons name={icon} size={44} color={colors.outline} style={styles.icon} /> : null}
      <MutedText variant="bodyMedium" style={styles.text}>
        {message}
      </MutedText>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { alignItems: "center", marginTop: 40, paddingHorizontal: 24 },
  icon: { marginBottom: 12 },
  text: { textAlign: "center" },
});
