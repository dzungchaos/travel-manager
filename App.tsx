import React from "react";
import { StatusBar } from "expo-status-bar";
import { PaperProvider } from "react-native-paper";
import { SafeAreaProvider } from "react-native-safe-area-context";
import { AuthProvider } from "./src/context/AuthContext";
import { ThemeProvider, useThemeContext } from "./src/context/ThemeContext";
import { FinanceProvider } from "./src/features/finance/FinanceContext";
import AppNavigator from "./src/navigation/AppNavigator";

/**
 * Split out from App so it sits *inside* ThemeProvider and can read the resolved theme —
 * PaperProvider and the status bar both need it, and neither can be configured from outside.
 */
function ThemedApp() {
  const { paperTheme, navigationTheme, isDark } = useThemeContext();

  return (
    <PaperProvider theme={paperTheme}>
      <AuthProvider>
        {/* Inside AuthProvider: the finance data is per-account, and its sync calls need a valid
            access token, so it must never mount before authentication is settled. */}
        <FinanceProvider>
          <AppNavigator theme={navigationTheme} />
        </FinanceProvider>
      </AuthProvider>
      {/* "light" here means light-coloured icons, i.e. what a dark background needs. */}
      <StatusBar style={isDark ? "light" : "dark"} />
    </PaperProvider>
  );
}

/**
 * App root, registered by `index.ts`. Sets up the provider chain in the order each layer needs its
 * dependency: `SafeAreaProvider` (no dependency) → `ThemeProvider` (needs nothing, produces the
 * theme objects everything else consumes) → `ThemedApp`, which is where `PaperProvider` (needs the
 * resolved theme), `AuthProvider` (needs nothing else here), and `FinanceProvider` (needs auth
 * settled — see the comment inside `ThemedApp`) get mounted.
 */
export default function App() {
  return (
    <SafeAreaProvider>
      <ThemeProvider>
        <ThemedApp />
      </ThemeProvider>
    </SafeAreaProvider>
  );
}
