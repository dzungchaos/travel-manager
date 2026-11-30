import * as SecureStore from "expo-secure-store";

// Thin wrapper around expo-secure-store (Keychain on iOS, Keystore-backed
// EncryptedSharedPreferences on Android) — the refresh token lives here, not in
// plain AsyncStorage, per mobile-app/CLAUDE.md §6.
export async function getItem(key: string): Promise<string | null> {
  return SecureStore.getItemAsync(key);
}

export async function setItem(key: string, value: string): Promise<void> {
  await SecureStore.setItemAsync(key, value);
}

export async function deleteItem(key: string): Promise<void> {
  await SecureStore.deleteItemAsync(key);
}
