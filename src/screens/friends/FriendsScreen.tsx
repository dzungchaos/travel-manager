import React, { useCallback, useEffect, useState } from "react";
import { FlatList, StyleSheet, View } from "react-native";
import { Avatar, Button, FAB, List, Modal, Portal, SegmentedButtons, Snackbar, Text, TextInput } from "react-native-paper";
import * as friendApi from "../../api/friendApi";
import * as userApi from "../../api/userApi";
import type { Friend } from "../../api/friendApi";
import type { PublicUser } from "../../api/userApi";
import { extractErrorMessage } from "../../utils/errorMessage";
import LoadingSpinner from "../../components/common/LoadingSpinner";

export default function FriendsScreen() {
  const [tab, setTab] = useState<"friends" | "requests">("friends");
  const [friends, setFriends] = useState<Friend[]>([]);
  const [pendingRequests, setPendingRequests] = useState<Friend[]>([]);
  const [loading, setLoading] = useState(true);
  const [snackbar, setSnackbar] = useState<string | null>(null);

  const [modalVisible, setModalVisible] = useState(false);
  const [searchPhone, setSearchPhone] = useState("");
  const [searching, setSearching] = useState(false);
  const [searchResult, setSearchResult] = useState<PublicUser | null>(null);
  const [searchError, setSearchError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [friendList, requestList] = await Promise.all([friendApi.listFriends(), friendApi.listPendingRequests()]);
      setFriends(friendList);
      setPendingRequests(requestList);
    } catch (e) {
      setSnackbar(extractErrorMessage(e, "Không thể tải danh sách bạn bè"));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  function openModal() {
    setSearchPhone("");
    setSearchResult(null);
    setSearchError(null);
    setModalVisible(true);
  }

  async function handleSearch() {
    if (!searchPhone) return;
    setSearching(true);
    setSearchResult(null);
    setSearchError(null);
    try {
      setSearchResult(await userApi.searchByPhone(searchPhone));
    } catch (e) {
      setSearchError(extractErrorMessage(e, "Không tìm thấy người dùng với số điện thoại này"));
    } finally {
      setSearching(false);
    }
  }

  async function handleConfirmSend() {
    setSending(true);
    try {
      await friendApi.sendFriendRequest(searchPhone);
      setModalVisible(false);
      setSnackbar("Đã gửi lời mời kết bạn");
      loadAll();
    } catch (e) {
      setSnackbar(extractErrorMessage(e, "Không thể gửi lời mời"));
    } finally {
      setSending(false);
    }
  }

  async function handleAccept(friendshipId: number) {
    try {
      await friendApi.acceptFriendRequest(friendshipId);
      setSnackbar("Đã chấp nhận lời mời");
      loadAll();
    } catch (e) {
      setSnackbar(extractErrorMessage(e, "Không thể chấp nhận lời mời"));
    }
  }

  async function handleReject(friendshipId: number) {
    try {
      await friendApi.rejectFriendRequest(friendshipId);
      setSnackbar("Đã từ chối lời mời");
      loadAll();
    } catch (e) {
      setSnackbar(extractErrorMessage(e, "Không thể từ chối lời mời"));
    }
  }

  async function handleUnfriend(friendshipId: number) {
    try {
      await friendApi.unfriend(friendshipId);
      setSnackbar("Đã hủy kết bạn");
      loadAll();
    } catch (e) {
      setSnackbar(extractErrorMessage(e, "Không thể hủy kết bạn"));
    }
  }

  if (loading) return <LoadingSpinner />;

  return (
    <View style={styles.flex}>
      <SegmentedButtons
        value={tab}
        onValueChange={(v) => setTab(v as "friends" | "requests")}
        style={styles.segmented}
        buttons={[
          { value: "friends", label: `Bạn bè (${friends.length})` },
          { value: "requests", label: `Lời mời (${pendingRequests.length})` },
        ]}
      />

      {tab === "friends" ? (
        <FlatList
          data={friends}
          keyExtractor={(item) => String(item.friendshipId)}
          ListEmptyComponent={<Text style={styles.empty}>Chưa có bạn bè nào</Text>}
          renderItem={({ item }) => (
            <List.Item
              title={item.displayName}
              description={item.phoneNumber}
              left={(props) => <Avatar.Icon {...props} icon="account" size={40} />}
              right={() => (
                <Button compact onPress={() => handleUnfriend(item.friendshipId)}>
                  Hủy kết bạn
                </Button>
              )}
            />
          )}
        />
      ) : (
        <FlatList
          data={pendingRequests}
          keyExtractor={(item) => String(item.friendshipId)}
          ListEmptyComponent={<Text style={styles.empty}>Không có lời mời nào</Text>}
          renderItem={({ item }) => (
            <List.Item
              title={item.displayName}
              description={item.phoneNumber}
              left={(props) => <Avatar.Icon {...props} icon="account" size={40} />}
              right={() => (
                <View style={styles.row}>
                  <Button compact onPress={() => handleAccept(item.friendshipId)}>
                    Chấp nhận
                  </Button>
                  <Button compact onPress={() => handleReject(item.friendshipId)}>
                    Từ chối
                  </Button>
                </View>
              )}
            />
          )}
        />
      )}

      <FAB icon="account-plus" style={styles.fab} onPress={openModal} label="Gửi lời mời" />

      <Portal>
        <Modal visible={modalVisible} onDismiss={() => setModalVisible(false)} contentContainerStyle={styles.modal}>
          <Text variant="titleMedium" style={styles.modalTitle}>
            Gửi lời mời kết bạn
          </Text>
          <Text variant="bodySmall" style={styles.modalSubtitle}>
            Nhập số điện thoại để tìm người bạn muốn kết bạn.
          </Text>
          <TextInput
            mode="outlined"
            label="Số điện thoại"
            keyboardType="phone-pad"
            value={searchPhone}
            onChangeText={(t) => {
              setSearchPhone(t);
              setSearchResult(null);
              setSearchError(null);
            }}
          />
          <Button onPress={handleSearch} loading={searching} style={styles.searchButton}>
            Tìm kiếm
          </Button>

          {searchError && (
            <Text variant="bodyMedium" style={styles.error}>
              {searchError}
            </Text>
          )}

          {searchResult && (
            <View style={styles.resultRow}>
              <Avatar.Icon icon="account" size={40} />
              <Text variant="bodyLarge" style={styles.resultName}>
                {searchResult.displayName}
              </Text>
              <Button mode="contained" onPress={handleConfirmSend} loading={sending}>
                Gửi lời mời
              </Button>
            </View>
          )}
        </Modal>
      </Portal>

      <Snackbar visible={!!snackbar} onDismiss={() => setSnackbar(null)} duration={3000}>
        {snackbar}
      </Snackbar>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  segmented: { margin: 16 },
  empty: { textAlign: "center", marginTop: 32, color: "#999" },
  row: { flexDirection: "row" },
  fab: { position: "absolute", right: 16, bottom: 16 },
  modal: { backgroundColor: "white", margin: 24, padding: 20, borderRadius: 8 },
  modalTitle: { marginBottom: 4 },
  modalSubtitle: { marginBottom: 12, color: "#666" },
  searchButton: { marginTop: 8 },
  error: { color: "#d32f2f", marginTop: 12 },
  resultRow: { flexDirection: "row", alignItems: "center", marginTop: 16, gap: 8 },
  resultName: { flex: 1 },
});
