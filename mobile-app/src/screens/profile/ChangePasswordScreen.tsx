import React, { useState } from "react";
import { StyleSheet, View } from "react-native";
import { Button, Text, TextInput } from "react-native-paper";
import ErrorText from "../../components/common/ErrorText";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { ProfileStackParamList } from "../../navigation/types";
import * as userApi from "../../api/userApi";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<ProfileStackParamList, "ChangePassword">;

/**
 * Change-password screen (`ProfileStackParamList.ChangePassword`, reached from `ProfileScreen`'s
 * "Đổi mật khẩu" button). Requires the current password + a new one >= 6 chars, calls
 * `userApi.changePassword`, and navigates back on success. Does not touch `AuthContext` — the
 * session stays valid (this endpoint doesn't rotate/revoke tokens), so no re-login is required.
 */
export default function ChangePasswordScreen({ navigation }: Props) {
  const [oldPassword, setOldPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit() {
    setError(null);
    if (newPassword.length < 6) {
      setError("Mật khẩu mới tối thiểu 6 ký tự");
      return;
    }
    setSubmitting(true);
    try {
      await userApi.changePassword({ oldPassword, newPassword });
      navigation.goBack();
    } catch (e) {
      setError(extractErrorMessage(e, "Không thể đổi mật khẩu"));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <View style={styles.container}>
      <TextInput mode="outlined" label="Mật khẩu cũ" secureTextEntry value={oldPassword} onChangeText={setOldPassword} style={styles.input} />
      <TextInput mode="outlined" label="Mật khẩu mới" secureTextEntry value={newPassword} onChangeText={setNewPassword} style={styles.input} />
      <ErrorText>{error}</ErrorText>
      <Button mode="contained" onPress={handleSubmit} loading={submitting}>
        Đổi mật khẩu
      </Button>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { padding: 16 },
  input: { marginBottom: 12 },
});
