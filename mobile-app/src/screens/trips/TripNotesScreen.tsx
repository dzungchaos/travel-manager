import React, { useCallback, useEffect, useState } from "react";
import { FlatList, StyleSheet, View } from "react-native";
import { Button, IconButton, List, Snackbar, Text, TextInput } from "react-native-paper";
import EmptyState from "../../components/common/EmptyState";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { TripsStackParamList } from "../../navigation/types";
import * as tripApi from "../../api/tripApi";
import type { TripMember, TripNote } from "../../api/tripApi";
import { formatDateTime } from "../../utils/dateFormatter";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<TripsStackParamList, "TripNotes">;

/**
 * Trip notes screen (`TripsStackParamList.TripNotes`, opened from the "Ghi chú" card on
 * `TripDetailScreen`). Free-text notes (e.g. a Google Photos link, a short comment) with no
 * structure beyond content + author + timestamp. Any trip member can delete any note, not just
 * their own — matches trip-service's own lack of per-note ownership (mobile-app/CLAUDE.md §6.6).
 * Pull-to-refresh re-fetches via `loadNotes`.
 */
export default function TripNotesScreen({ route }: Props) {
  const { tripId } = route.params;
  const [notes, setNotes] = useState<TripNote[]>([]);
  const [members, setMembers] = useState<TripMember[]>([]);
  const [content, setContent] = useState("");
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [snackbar, setSnackbar] = useState<string | null>(null);

  const loadNotes = useCallback(async () => {
    setNotes(await tripApi.listTripNotes(tripId));
  }, [tripId]);

  useEffect(() => {
    async function loadAll() {
      setLoading(true);
      try {
        const [, memberList] = await Promise.all([loadNotes(), tripApi.listTripMembers(tripId)]);
        setMembers(memberList);
      } catch (e) {
        setSnackbar(extractErrorMessage(e, "Không thể tải ghi chú"));
      } finally {
        setLoading(false);
      }
    }
    loadAll();
  }, [tripId, loadNotes]);

  async function handleAdd() {
    if (!content.trim()) {
      setSnackbar("Vui lòng nhập nội dung ghi chú");
      return;
    }
    setSubmitting(true);
    try {
      await tripApi.createTripNote(tripId, content.trim());
      setContent("");
      await loadNotes();
    } catch (e) {
      setSnackbar(extractErrorMessage(e, "Không thể thêm ghi chú"));
    } finally {
      setSubmitting(false);
    }
  }

  async function handleDelete(noteId: number) {
    try {
      await tripApi.deleteTripNote(tripId, noteId);
      await loadNotes();
    } catch (e) {
      setSnackbar(extractErrorMessage(e, "Không thể xóa ghi chú"));
    }
  }

  function displayNameOf(userId: number): string {
    return members.find((m) => m.userId === userId)?.displayName ?? `#${userId}`;
  }

  return (
    <View style={styles.container}>
      <TextInput
        mode="outlined"
        label="Ghi chú"
        placeholder="VD: link folder ảnh Google Photos, cảm nghĩ về chuyến đi..."
        value={content}
        onChangeText={setContent}
        multiline
        style={styles.input}
      />
      <Button mode="contained" onPress={handleAdd} loading={submitting} style={styles.addButton}>
        Thêm ghi chú
      </Button>

      <FlatList
        data={notes}
        keyExtractor={(item) => String(item.id)}
        refreshing={loading}
        onRefresh={loadNotes}
        ListEmptyComponent={!loading ? <EmptyState message="Chưa có ghi chú nào" icon="note-text-outline" /> : undefined}
        renderItem={({ item }) => (
          <List.Item
            title={item.content}
            titleNumberOfLines={5}
            description={`${displayNameOf(item.createdBy)} · ${formatDateTime(item.createdAt)}`}
            right={(props) => <IconButton {...props} icon="delete-outline" onPress={() => handleDelete(item.id)} />}
          />
        )}
      />

      <Snackbar visible={!!snackbar} onDismiss={() => setSnackbar(null)} duration={3000}>
        {snackbar}
      </Snackbar>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, padding: 16 },
  input: { marginBottom: 12 },
  addButton: { marginBottom: 12 },
});
