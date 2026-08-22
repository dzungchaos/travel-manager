import React, { useState } from "react";
import { StyleSheet, View } from "react-native";
import { Button, Text, TextInput } from "react-native-paper";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { AuthStackParamList } from "../../navigation/types";
import * as authApi from "../../api/authApi";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<AuthStackParamList, "ForgotPassword">;

export default function ForgotPasswordScreen({ navigation }: Props) {
  const [phoneNumber, setPhoneNumber] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [submitted, setSubmitted] = useState(false);

  async function handleSubmit() {
    setError(null);
    if (!phoneNumber) {
      setError("Vui lòng nhập số điện thoại");
      return;
    }
    setSubmitting(true);
    try {
      await authApi.forgotPassword(phoneNumber);
      setSubmitted(true);
    } catch (e) {
      setError(extractErrorMessage(e, "Không thể gửi yêu cầu, vui lòng thử lại"));
    } finally {
      setSubmitting(false);
    }
  }

  if (submitted) {
    return (
      <View style={styles.container}>
        <Text variant="headlineSmall" style={styles.title}>
          Yêu cầu đã được gửi
        </Text>
        <Text variant="bodyMedium" style={styles.subtitle}>
          Vui lòng chờ admin liên hệ lại để cấp mật khẩu mới cho bạn.
        </Text>
        <Button mode="contained" onPress={() => navigation.navigate("Login")}>
          Về trang đăng nhập
        </Button>
      </View>
    );
  }

  return (
    <View style={styles.container}>
      <Text variant="headlineMedium" style={styles.title}>
        Quên mật khẩu
      </Text>
      <Text variant="bodyMedium" style={styles.subtitle}>
        Nhập số điện thoại của bạn. Admin sẽ được thông báo và liên hệ lại để đặt mật khẩu mới.
      </Text>
      <TextInput
        mode="outlined"
        label="Số điện thoại"
        keyboardType="phone-pad"
        value={phoneNumber}
        onChangeText={setPhoneNumber}
        style={styles.input}
      />
      {error && (
        <Text variant="bodyMedium" style={styles.error}>
          {error}
        </Text>
      )}
      <Button mode="contained" onPress={handleSubmit} loading={submitting} style={styles.input}>
        Gửi yêu cầu
      </Button>
      <Button compact onPress={() => navigation.navigate("Login")}>
        Quay lại đăng nhập
      </Button>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, justifyContent: "center", padding: 24 },
  title: { textAlign: "center", marginBottom: 12 },
  subtitle: { textAlign: "center", marginBottom: 24, color: "#666" },
  input: { marginBottom: 12 },
  error: { color: "#d32f2f", marginBottom: 12, textAlign: "center" },
});
