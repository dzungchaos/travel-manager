import React, { useState } from "react";
import { StyleSheet, View } from "react-native";
import { Button, Text, TextInput } from "react-native-paper";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { ProfileStackParamList } from "../../navigation/types";
import * as userApi from "../../api/userApi";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<ProfileStackParamList, "ChangePassword">;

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
      {error && (
        <Text variant="bodyMedium" style={styles.error}>
          {error}
        </Text>
      )}
      <Button mode="contained" onPress={handleSubmit} loading={submitting}>
        Đổi mật khẩu
      </Button>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { padding: 16 },
  input: { marginBottom: 12 },
  error: { color: "#d32f2f", marginBottom: 12, textAlign: "center" },
});
