/**
 * Raw colour tokens for the app's Material Design 3 palette — the single source of truth for
 * every colour used in the UI. Nothing here imports from React or react-native-paper, so this
 * file can be lifted into any other project (or a web client) unchanged.
 *
 * Design intent: a soft "xanh cốm" (young-rice green) seed warmed by a sand-amber secondary and
 * a muted rose tertiary. Deliberately low-saturation so long lists of expenses stay readable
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
  primary: "#6E9B4E",
  onPrimary: "#FFFFFF",
  primaryContainer: "#DCF0C4",
  onPrimaryContainer: "#1B2E0C",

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

  background: "#F6FAF1",
  onBackground: "#1A1C18",
  surface: "#FFFFFF",
  onSurface: "#1A1C18",
  surfaceVariant: "#DFE8D4",
  onSurfaceVariant: "#43483D",
  surfaceDisabled: "rgba(26, 28, 24, 0.12)",
  onSurfaceDisabled: "rgba(26, 28, 24, 0.38)",

  outline: "#73796B",
  outlineVariant: "#C2CBB8",
  inverseSurface: "#2F312B",
  inverseOnSurface: "#F1F1E9",
  inversePrimary: "#9ACB74",

  shadow: "#000000",
  scrim: "#000000",
  backdrop: "rgba(41, 50, 37, 0.4)",

  elevation: {
    level0: "transparent",
    level1: "#F1F7EA",
    level2: "#ECF4E4",
    level3: "#E6F0DC",
    level4: "#E4EFD9",
    level5: "#E0ECD3",
  },

  income: "#2E7D32",
  expense: "#C62828",
  offline: "#8A6D1F",
};

export const darkColors: AppColorScheme = {
  primary: "#9ACB74",
  onPrimary: "#16290A",
  primaryContainer: "#3D5A28",
  onPrimaryContainer: "#DCF0C4",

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

  background: "#12140F",
  onBackground: "#E2E3DA",
  surface: "#191C15",
  onSurface: "#E2E3DA",
  surfaceVariant: "#43483D",
  onSurfaceVariant: "#C2CBB8",
  surfaceDisabled: "rgba(226, 227, 218, 0.12)",
  onSurfaceDisabled: "rgba(226, 227, 218, 0.38)",

  outline: "#8C9284",
  outlineVariant: "#43483D",
  inverseSurface: "#E2E3DA",
  inverseOnSurface: "#2F312B",
  inversePrimary: "#6E9B4E",

  shadow: "#000000",
  scrim: "#000000",
  backdrop: "rgba(37, 44, 33, 0.4)",

  elevation: {
    level0: "transparent",
    level1: "#1D2418",
    level2: "#21291B",
    level3: "#252F1E",
    level4: "#26311F",
    level5: "#293522",
  },

  income: "#81C784",
  expense: "#EF9A9A",
  offline: "#E6C86E",
};
