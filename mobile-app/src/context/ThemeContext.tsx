import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from "react";
import { useColorScheme } from "react-native";
import { appDarkTheme, appLightTheme, navigationDarkTheme, navigationLightTheme, type AppTheme } from "../theme";
import { asyncStoragePreferences, type PreferenceStorage } from "../storage/preferenceStorage";

const THEME_PREFERENCE_KEY = "settings.themeMode";

/** "system" follows the OS Night Mode switch; the other two pin the app regardless of the OS. */
export type ThemeMode = "system" | "light" | "dark";

const THEME_MODES: readonly ThemeMode[] = ["system", "light", "dark"];

function isThemeMode(value: string | null): value is ThemeMode {
  return value !== null && (THEME_MODES as readonly string[]).includes(value);
}

interface ThemeContextValue {
  /** What the user picked (may be "system"). */
  mode: ThemeMode;
  /** What that resolves to right now, after consulting the OS when mode is "system". */
  isDark: boolean;
  /** The react-native-paper theme object (light or dark) matching `isDark` — pass to
   * `PaperProvider`. Prefer `useAppTheme()` from `src/theme/index.ts` at component call sites
   * rather than reading this field directly; it exists mainly for `App.tsx`'s provider wiring. */
  paperTheme: AppTheme;
  /** The `@react-navigation` theme object matching `isDark` — pass to `NavigationContainer`. */
  navigationTheme: typeof navigationLightTheme;
  /** Changes the mode and persists the choice. */
  setMode: (mode: ThemeMode) => void;
}

const ThemeContext = createContext<ThemeContextValue | null>(null);

interface ThemeProviderProps {
  children: React.ReactNode;
  /** Injectable so tests (and any reuse outside this app) aren't tied to AsyncStorage. */
  storage?: PreferenceStorage;
}

/**
 * Owns Night Mode / colour-scheme state for the whole app — the resolved light/dark theme objects
 * for both react-native-paper and `@react-navigation`, plus the user's Sáng/Tối/Hệ thống choice.
 * Wraps everything in `App.tsx` (outermost provider, since `PaperProvider` and `NavigationContainer`
 * both need its output). Consume via `useThemeContext`; most components should instead read colours
 * through `useAppTheme()` (`src/theme/index.ts`), which is just `useTheme<AppTheme>()` against
 * whatever `paperTheme` this provider installed.
 *
 * **State managed:** `mode` (persisted user choice), `isDark` (resolved: follows the OS via
 * `useColorScheme()` when `mode === "system"`, otherwise pinned).
 *
 * **When to use:** only `ThemeModePicker` (the Sáng/Tối/Hệ thống switch on `ProfileScreen`) and
 * `App.tsx` need this context directly — every other component should read `useAppTheme().colors`
 * instead of branching on `isDark` itself, so a new colour or a palette change never requires
 * touching call sites.
 *
 * **Cleanup:** `isMountedRef` guards the one `setState` that follows an async read (restoring the
 * saved preference on mount) against firing after an unlikely fast unmount; `useColorScheme`'s own
 * OS-appearance subscription is managed by React Native itself, not by this provider.
 */
export function ThemeProvider({ children, storage = asyncStoragePreferences }: ThemeProviderProps) {
  // useColorScheme subscribes to the OS appearance and re-renders on change, so flipping Android's
  // Night Mode updates the app live while mode === "system".
  const systemScheme = useColorScheme();
  const [mode, setModeState] = useState<ThemeMode>("system");
  const isMountedRef = useRef(true);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  // Restore the saved choice once on mount. Until it arrives we render with "system", which is
  // the same default the user would get on a fresh install — no flash of the wrong theme for
  // anyone who never changed the setting.
  useEffect(() => {
    void storage.read(THEME_PREFERENCE_KEY).then((saved) => {
      if (isMountedRef.current && isThemeMode(saved)) {
        setModeState(saved);
      }
    });
  }, [storage]);

  const setMode = useCallback(
    (next: ThemeMode) => {
      setModeState(next);
      void storage.write(THEME_PREFERENCE_KEY, next);
    },
    [storage]
  );

  const value = useMemo<ThemeContextValue>(() => {
    const isDark = mode === "system" ? systemScheme === "dark" : mode === "dark";
    return {
      mode,
      isDark,
      paperTheme: isDark ? appDarkTheme : appLightTheme,
      navigationTheme: isDark ? navigationDarkTheme : navigationLightTheme,
      setMode,
    };
  }, [mode, systemScheme, setMode]);

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

/** Reads {@link ThemeContext}; throws if called outside a `ThemeProvider`. */
export function useThemeContext(): ThemeContextValue {
  const context = useContext(ThemeContext);
  if (!context) {
    throw new Error("useThemeContext must be used within a ThemeProvider");
  }
  return context;
}
