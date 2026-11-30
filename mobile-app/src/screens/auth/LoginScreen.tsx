import React, { useState } from "react";
import { Image, KeyboardAvoidingView, Platform, StyleSheet, View } from "react-native";
import { Button, Text, TextInput } from "react-native-paper";
import ErrorText from "../../components/common/ErrorText";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { AuthStackParamList } from "../../navigation/types";
import { useAuth } from "../../hooks/useAuth";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<AuthStackParamList, "Login">;

/**
 * Sign-in screen (`AuthStackParamList.Login`), the initial route of `AuthNavigator` for a signed-
 * out user. Validates both fields are non-empty client-side, then calls `useAuth().login`; a
 * successful login flips `AuthContext`'s `isAuthenticated` and `AppNavigator` switches to
 * `MainNavigator` on its own — this screen does not navigate away itself. Links to Register and
 * ForgotPassword.
 */
export default function LoginScreen({ navigation }: Props) {
  const { login } = useAuth();
  const [phoneNumber, setPhoneNumber] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit() {
    setError(null);
    if (!phoneNumber || !password) {
      setError("Vui lòng nhập số điện thoại và mật khẩu");
      return;
    }
    setSubmitting(true);
    try {
      await login({ phoneNumber, password });
    } catch (e) {
      setError(extractErrorMessage(e, "Số điện thoại hoặc mật khẩu không đúng"));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <KeyboardAvoidingView style={styles.container} behavior={Platform.OS === "ios" ? "padding" : undefined}>
      <Image source={require("../../../assets/logo.png")} style={styles.logo} resizeMode="contain" />
      <Text variant="headlineMedium" style={styles.title}>
        Đăng nhập
      </Text>
      <TextInput
        mode="outlined"
        label="Số điện thoại"
        keyboardType="phone-pad"
        value={phoneNumber}
        onChangeText={setPhoneNumber}
        style={styles.input}
        testID="login-phone-input"
      />
      <TextInput
        mode="outlined"
        label="Mật khẩu"
        secureTextEntry
        value={password}
        onChangeText={setPassword}
        style={styles.input}
        testID="login-password-input"
      />
      <ErrorText testID="login-error">{error}</ErrorText>
      <Button
        mode="contained"
        onPress={handleSubmit}
        loading={submitting}
        style={styles.input}
        testID="login-submit-button"
      >
        Đăng nhập
      </Button>
      <View style={styles.links}>
        <Button compact onPress={() => navigation.navigate("Register")}>
          Chưa có tài khoản?
        </Button>
        <Button compact onPress={() => navigation.navigate("ForgotPassword")}>
          Quên mật khẩu?
        </Button>
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, justifyContent: "center", padding: 24 },
  logo: { width: 88, height: 88, alignSelf: "center", marginBottom: 12 },
  title: { textAlign: "center", marginBottom: 24 },
  input: { marginBottom: 12 },
  links: { flexDirection: "row", justifyContent: "space-between" },
});
