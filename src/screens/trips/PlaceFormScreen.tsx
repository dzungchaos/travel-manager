import React, { useState } from "react";
import { ScrollView, StyleSheet } from "react-native";
import { Button, Text, TextInput } from "react-native-paper";
import ErrorText from "../../components/common/ErrorText";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { TripsStackParamList } from "../../navigation/types";
import * as placeApi from "../../api/placeApi";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<TripsStackParamList, "PlaceForm">;

export default function PlaceFormScreen({ route, navigation }: Props) {
  const { tripId } = route.params;
  const [name, setName] = useState("");
  const [googleMapsUrl, setGoogleMapsUrl] = useState("");
  const [note, setNote] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit() {
    setError(null);
    if (!name || !googleMapsUrl) {
      setError("Vui lòng nhập tên địa điểm và URL Google Maps");
      return;
    }
    setSubmitting(true);
    try {
      await placeApi.createPlace(tripId, { name, googleMapsUrl, note: note || undefined });
      navigation.goBack();
    } catch (e) {
      setError(extractErrorMessage(e, "Không thể thêm địa điểm"));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <TextInput mode="outlined" label="Tên địa điểm" value={name} onChangeText={setName} style={styles.input} />
      <TextInput
        mode="outlined"
        label="URL Google Maps"
        value={googleMapsUrl}
        onChangeText={setGoogleMapsUrl}
        style={styles.input}
      />
      <TextInput mode="outlined" label="Ghi chú (tùy chọn)" value={note} onChangeText={setNote} style={styles.input} multiline />
      <ErrorText>{error}</ErrorText>
      <Button mode="contained" onPress={handleSubmit} loading={submitting}>
        Thêm địa điểm
      </Button>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { padding: 16 },
  input: { marginBottom: 12 },
});
