import AsyncStorage from "@react-native-async-storage/async-storage";

/**
 * Non-sensitive user preferences (theme choice, and anything similar later). Deliberately NOT
 * expo-secure-store — that's reserved for the refresh token (see ./secureStorage); encrypting a
 * theme name buys nothing and makes every read slower.
 *
 * Exposed as an interface so callers depend on the contract rather than on AsyncStorage itself:
 * tests can pass an in-memory implementation, and swapping the backing store later touches only
 * this file.
 */
export interface PreferenceStorage {
  read(key: string): Promise<string | null>;
  write(key: string, value: string): Promise<void>;
  remove(key: string): Promise<void>;
}

export const asyncStoragePreferences: PreferenceStorage = {
  async read(key) {
    try {
      return await AsyncStorage.getItem(key);
    } catch {
      // A preference is never worth crashing the app over — fall back to the caller's default.
      return null;
    }
  },
  async write(key, value) {
    try {
      await AsyncStorage.setItem(key, value);
    } catch {
      // Ignored for the same reason.
    }
  },
  async remove(key) {
    try {
      await AsyncStorage.removeItem(key);
    } catch {
      // Ignored for the same reason.
    }
  },
};

/** In-memory implementation for tests and previews — no native module required. */
export function createInMemoryPreferences(seed: Record<string, string> = {}): PreferenceStorage {
  const store = new Map<string, string>(Object.entries(seed));
  return {
    async read(key) {
      return store.get(key) ?? null;
    },
    async write(key, value) {
      store.set(key, value);
    },
    async remove(key) {
      store.delete(key);
    },
  };
}
