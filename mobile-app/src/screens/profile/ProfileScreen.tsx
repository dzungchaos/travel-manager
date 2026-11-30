import React, { useEffect, useState } from "react";
import { ScrollView, StyleSheet, View } from "react-native";
import { Button, Divider, Snackbar, TextInput } from "react-native-paper";
import MutedText from "../../components/common/MutedText";
import ThemeModePicker from "../../components/common/ThemeModePicker";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { ProfileStackParamList } from "../../navigation/types";
import { useAuth } from "../../hooks/useAuth";
import * as userApi from "../../api/userApi";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<ProfileStackParamList, "Profile">;

/**
 * Profile tab landing screen (`ProfileStackParamList.Profile`). Lets the user edit display name/
 * avatar URL (`userApi.updateMyProfile`, then `AuthContext.refreshProfile` to pull the saved
 * values back), links to `ChangePassword`, embeds the Night-Mode switch (`ThemeModePicker`), and
 * signs out via `useAuth().logout`.
 */
export default function ProfileScreen({ navigation }: Props) {
  const { user, refreshProfile, logout } = useAuth();
  const [displayName, setDisplayName] = useState(user?.displayName ?? "");
  const [avatarUrl, setAvatarUrl] = useState(user?.avatarUrl ?? "");
  const [snackbar, setSnackbar] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    setDisplayName(user?.displayName ?? "");
    setAvatarUrl(user?.avatarUrl ?? "");
  }, [user]);

  async function handleSave() {
    setSaving(true);
    try {
      await userApi.updateMyProfile({ displayName, avatarUrl: avatarUrl || undefined });
      await refreshProfile();
      setSnackbar("Đã cập nhật hồ sơ");
    } catch (e) {
      setSnackbar(extractErrorMessage(e, "Không thể cập nhật hồ sơ"));
    } finally {
      setSaving(false);
    }
  }

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <MutedText variant="bodyMedium" style={styles.phone}>
        Số điện thoại: {user?.phoneNumber}
      </MutedText>
      <TextInput mode="outlined" label="Tên hiển thị" value={displayName} onChangeText={setDisplayName} style={styles.input} />
      <TextInput mode="outlined" label="Ảnh đại diện (URL)" value={avatarUrl} onChangeText={setAvatarUrl} style={styles.input} />
      <Button mode="contained" onPress={handleSave} loading={saving} style={styles.input}>
        Lưu thay đổi
      </Button>
      <Button onPress={() => navigation.navigate("ChangePassword")} style={styles.spacedButton}>
        Đổi mật khẩu
      </Button>

      <Divider style={styles.divider} />
      <ThemeModePicker />
      <Divider style={styles.divider} />

      <Button mode="outlined" onPress={() => logout()}>
        Đăng xuất
      </Button>

      <Snackbar visible={!!snackbar} onDismiss={() => setSnackbar(null)} duration={3000}>
        {snackbar}
      </Snackbar>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { padding: 16 },
  phone: { marginBottom: 16 },
  input: { marginBottom: 12 },
  spacedButton: { marginBottom: 4 },
  divider: { marginVertical: 16 },
});
