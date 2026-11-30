/**
 * Binds the raw palette (./palette) to the two theming systems this app uses — react-native-paper
 * (components) and @react-navigation (headers, tab bar, screen backgrounds). Keeping the binding
 * here means screens never import palette colours directly: they read `useAppTheme().colors`,
 * so switching light/dark is a single provider-level change instead of per-screen conditionals.
 */
import { MD3DarkTheme, MD3LightTheme, useTheme } from "react-native-paper";
import {
  DarkTheme as NavigationDarkTheme,
  DefaultTheme as NavigationDefaultTheme,
  type Theme as NavigationTheme,
} from "@react-navigation/native";
import { darkColors, lightColors, type AppColorScheme } from "./palette";

/** Paper's MD3 theme widened with this app's extra semantic colours (income/expense/offline). */
export type AppTheme = typeof MD3LightTheme & { colors: AppColorScheme };

export const appLightTheme: AppTheme = {
  ...MD3LightTheme,
  colors: { ...MD3LightTheme.colors, ...lightColors },
};

export const appDarkTheme: AppTheme = {
  ...MD3DarkTheme,
  colors: { ...MD3DarkTheme.colors, ...darkColors },
};

/** React Navigation needs its own (much smaller) colour contract — derive it from the same source
 * so a header can never drift out of sync with the surface it sits above. */
function toNavigationTheme(base: NavigationTheme, colors: AppColorScheme): NavigationTheme {
  return {
    ...base,
    colors: {
      ...base.colors,
      primary: colors.primary,
      background: colors.background,
      // Deliberately the tonal container (not `surface`) — headers and the bottom tab bar
      // are meant to read as a visibly-green "brand frame" around white content cards, not
      // blend into them. Both header and tab bar pull their background from this same
      // `card` token (react-navigation's contract), so this one change covers both.
      card: colors.primaryContainer,
      text: colors.onPrimaryContainer,
      border: colors.outlineVariant,
      notification: colors.tertiary,
    },
  };
}

export const navigationLightTheme = toNavigationTheme(NavigationDefaultTheme, lightColors);
export const navigationDarkTheme = toNavigationTheme(NavigationDarkTheme, darkColors);

/** Typed accessor so screens get `colors.income` etc. without casting at every call site. */
export const useAppTheme = () => useTheme<AppTheme>();

export type { AppColorScheme };
