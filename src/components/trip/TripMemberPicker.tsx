import React, { useState } from "react";
import { FlatList, StyleSheet, View } from "react-native";
import { Avatar, Button, List, Searchbar, Text } from "react-native-paper";
import * as friendApi from "../../api/friendApi";
import * as tripApi from "../../api/tripApi";
import type { TripMember } from "../../api/tripApi";
import type { Friend } from "../../api/friendApi";
import { extractErrorMessage } from "../../utils/errorMessage";

interface Props {
  tripId: number;
  members: TripMember[];
  onMemberAdded: () => void;
  onError: (message: string) => void;
}

export default function TripMemberPicker({ tripId, members, onMemberAdded, onError }: Props) {
  const [searchTerm, setSearchTerm] = useState("");
  const [results, setResults] = useState<Friend[] | null>(null);
  const [searching, setSearching] = useState(false);
  const [addingUserId, setAddingUserId] = useState<number | null>(null);

  const memberUserIds = new Set(members.map((m) => m.userId));

  async function handleSearch() {
    if (!searchTerm) return;
    setSearching(true);
    try {
      setResults(await friendApi.searchFriends(searchTerm));
    } catch (e) {
      onError(extractErrorMessage(e, "Không thể tìm kiếm bạn bè"));
    } finally {
      setSearching(false);
    }
  }

  async function handleAdd(friendUserId: number) {
    setAddingUserId(friendUserId);
    try {
      await tripApi.addTripMember(tripId, friendUserId);
      onMemberAdded();
    } catch (e) {
      onError(extractErrorMessage(e, "Không thể thêm thành viên (chỉ thêm được bạn bè)"));
    } finally {
      setAddingUserId(null);
    }
  }

  return (
    <View>
      <Searchbar
        placeholder="Tìm bạn bè theo tên để thêm"
        value={searchTerm}
        onChangeText={setSearchTerm}
        onSubmitEditing={handleSearch}
        loading={searching}
      />
      {results && (
        <FlatList
          data={results}
          keyExtractor={(item) => String(item.userId)}
          style={styles.results}
          ListEmptyComponent={<Text style={styles.empty}>Không tìm thấy bạn bè phù hợp</Text>}
          renderItem={({ item }) => (
            <List.Item
              title={item.displayName}
              left={(props) => <Avatar.Icon {...props} icon="account" size={36} />}
              right={() =>
                memberUserIds.has(item.userId) ? (
                  <Text style={styles.added}>Đã là thành viên</Text>
                ) : (
                  <Button compact loading={addingUserId === item.userId} onPress={() => handleAdd(item.userId)}>
                    Thêm
                  </Button>
                )
              }
            />
          )}
        />
      )}

      <Text variant="titleSmall" style={styles.memberListTitle}>
        Thành viên ({members.length})
      </Text>
      {members.map((m) => (
        <List.Item key={m.userId} title={m.displayName} left={(props) => <Avatar.Icon {...props} icon="account" size={36} />} />
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  results: { maxHeight: 240, marginTop: 8 },
  empty: { textAlign: "center", padding: 16, color: "#999" },
  added: { alignSelf: "center", color: "#999" },
  memberListTitle: { marginTop: 16, marginBottom: 4 },
});
