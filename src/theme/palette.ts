/**
 * Raw colour tokens for the app's Material Design 3 palette — the single source of truth for
 * every colour used in the UI. Nothing here imports from React or react-native-paper, so this
 * file can be lifted into any other project (or a web client) unchanged.
 *
 * Design intent: a calm teal seed (travel/outdoors) warmed by a sand-amber secondary and a
 * muted rose tertiary. Deliberately low-saturation so long lists of expenses stay readable
 * rather than shouting; the previous UI used bare framework defaults (flat white/grey).
 *
 * Both schemes satisfy MD3's contrast pairings: every `onX` token is legible on its `X`.
 */

/** Semantic colours that carry the same meaning in both schemes but need different shades. */
export interface AppColorScheme {
  primary: string;
  onPrimary: string;
  primaryContainer: string;
  onPrimaryContainer: string;

  secondary: string;
  onSecondary: string;
  secondaryContainer: string;
  onSecondaryContainer: string;

  tertiary: string;
  onTertiary: string;
  tertiaryContainer: string;
  onTertiaryContainer: string;

  error: string;
  onError: string;
  errorContainer: string;
  onErrorContainer: string;

  background: string;
  onBackground: string;
  surface: string;
  onSurface: string;
  surfaceVariant: string;
  onSurfaceVariant: string;
  surfaceDisabled: string;
  onSurfaceDisabled: string;

  outline: string;
  outlineVariant: string;
  inverseSurface: string;
  inverseOnSurface: string;
  inversePrimary: string;

  shadow: string;
  scrim: string;
  backdrop: string;

  elevation: {
    level0: string;
    level1: string;
    level2: string;
    level3: string;
    level4: string;
    level5: string;
  };

  /** Non-MD3 additions used by this app's own components. */
  income: string;
  expense: string;
  offline: string;
}

export const lightColors: AppColorScheme = {
  primary: "#2E7D6F",
  onPrimary: "#FFFFFF",
  primaryContainer: "#B5E9DC",
  onPrimaryContainer: "#00201A",

  secondary: "#7A5C3E",
  onSecondary: "#FFFFFF",
  secondaryContainer: "#F6DFC5",
  onSecondaryContainer: "#2C1A05",

  tertiary: "#7D5260",
  onTertiary: "#FFFFFF",
  tertiaryContainer: "#FFD9E3",
  onTertiaryContainer: "#31101D",

  error: "#B3261E",
  onError: "#FFFFFF",
  errorContainer: "#F9DEDC",
  onErrorContainer: "#410E0B",

  background: "#F5FAF8",
  onBackground: "#191C1B",
  surface: "#FFFFFF",
  onSurface: "#191C1B",
  surfaceVariant: "#DBE5E1",
  onSurfaceVariant: "#3F4946",
  surfaceDisabled: "rgba(25, 28, 27, 0.12)",
  onSurfaceDisabled: "rgba(25, 28, 27, 0.38)",

  outline: "#6F7976",
  outlineVariant: "#BFC9C5",
  inverseSurface: "#2E3130",
  inverseOnSurface: "#EFF1EF",
  inversePrimary: "#7FD4C1",

  shadow: "#000000",
  scrim: "#000000",
  backdrop: "rgba(41, 50, 47, 0.4)",

  elevation: {
    level0: "transparent",
    level1: "#F0F7F5",
    level2: "#EAF3F0",
    level3: "#E4EFEC",
    level4: "#E2EEEA",
    level5: "#DEEBE7",
  },

  income: "#2E7D32",
  expense: "#C62828",
  offline: "#8A6D1F",
};

export const darkColors: AppColorScheme = {
  primary: "#7FD4C1",
  onPrimary: "#00382F",
  primaryContainer: "#005144",
  onPrimaryContainer: "#9CF1DD",

  secondary: "#DCC0A0",
  onSecondary: "#432C15",
  secondaryContainer: "#5C432A",
  onSecondaryContainer: "#F6DFC5",

  tertiary: "#EFB8C8",
  onTertiary: "#4A2532",
  tertiaryContainer: "#633B48",
  onTertiaryContainer: "#FFD9E3",

  error: "#F2B8B5",
  onError: "#601410",
  errorContainer: "#8C1D18",
  onErrorContainer: "#F9DEDC",

  background: "#0F1513",
  onBackground: "#E1E3E1",
  surface: "#171D1B",
  onSurface: "#E1E3E1",
  surfaceVariant: "#3F4946",
  onSurfaceVariant: "#BFC9C5",
  surfaceDisabled: "rgba(225, 227, 225, 0.12)",
  onSurfaceDisabled: "rgba(225, 227, 225, 0.38)",

  outline: "#899390",
  outlineVariant: "#3F4946",
  inverseSurface: "#E1E3E1",
  inverseOnSurface: "#2E3130",
  inversePrimary: "#2E7D6F",

  shadow: "#000000",
  scrim: "#000000",
  backdrop: "rgba(41, 50, 47, 0.4)",

  elevation: {
    level0: "transparent",
    level1: "#1D2523",
    level2: "#212A28",
    level3: "#25302D",
    level4: "#26322F",
    level5: "#293633",
  },

  income: "#81C784",
  expense: "#EF9A9A",
  offline: "#E6C86E",
};
