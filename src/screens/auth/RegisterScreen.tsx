import React, { useState } from "react";
import { KeyboardAvoidingView, Platform, ScrollView, StyleSheet } from "react-native";
import { Button, Text, TextInput } from "react-native-paper";
import ErrorText from "../../components/common/ErrorText";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { AuthStackParamList } from "../../navigation/types";
import { useAuth } from "../../hooks/useAuth";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<AuthStackParamList, "Register">;

/**
 * Sign-up screen (`AuthStackParamList.Register`, reached from `LoginScreen`'s "Chưa có tài khoản?"
 * link). Validates all fields present and password >= 6 chars client-side, then calls
 * `useAuth().register`; like `LoginScreen`, a success flips `AuthContext` state and
 * `AppNavigator` handles the transition to the signed-in app on its own.
 */
export default function RegisterScreen({ navigation }: Props) {
  const { register } = useAuth();
  const [displayName, setDisplayName] = useState("");
  const [phoneNumber, setPhoneNumber] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit() {
    setError(null);
    if (!displayName || !phoneNumber || !password) {
      setError("Vui lòng nhập đầy đủ thông tin");
      return;
    }
    if (password.length < 6) {
      setError("Mật khẩu tối thiểu 6 ký tự");
      return;
    }
    setSubmitting(true);
    try {
      await register({ displayName, phoneNumber, password });
    } catch (e) {
      setError(extractErrorMessage(e, "Đăng ký thất bại"));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <KeyboardAvoidingView style={styles.flex} behavior={Platform.OS === "ios" ? "padding" : undefined}>
      <ScrollView contentContainerStyle={styles.container}>
        <Text variant="headlineMedium" style={styles.title}>
          Đăng ký
        </Text>
        <TextInput mode="outlined" label="Tên hiển thị" value={displayName} onChangeText={setDisplayName} style={styles.input} />
        <TextInput
          mode="outlined"
          label="Số điện thoại"
          keyboardType="phone-pad"
          value={phoneNumber}
          onChangeText={setPhoneNumber}
          style={styles.input}
        />
        <TextInput mode="outlined" label="Mật khẩu" secureTextEntry value={password} onChangeText={setPassword} style={styles.input} />
        <ErrorText>{error}</ErrorText>
        <Button mode="contained" onPress={handleSubmit} loading={submitting} style={styles.input}>
          Đăng ký
        </Button>
        <Button compact onPress={() => navigation.navigate("Login")}>
          Đã có tài khoản? Đăng nhập
        </Button>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  container: { justifyContent: "center", padding: 24, flexGrow: 1 },
  title: { textAlign: "center", marginBottom: 24 },
  input: { marginBottom: 12 },
});
