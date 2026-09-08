import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";

const STORAGE_KEY = "themeMode";
const ThemeContext = createContext(null);

/**
 * Resolves the initial theme mode: the user's saved choice (`localStorage["themeMode"]`) if
 * present, else the OS/browser's `prefers-color-scheme`. Used only as `ThemeProvider`'s
 * `useState` initializer.
 * @returns {"light"|"dark"}
 */
function readStoredMode() {
  try {
    const stored = localStorage.getItem(STORAGE_KEY);
    if (stored === "light" || stored === "dark") return stored;
  } catch {
    // localStorage unavailable (private mode, disabled) — fall through to system preference
  }
  return window.matchMedia?.("(prefers-color-scheme: dark)").matches ? "dark" : "light";
}

/**
 * Provides the app-wide Night Mode state (`"light"|"dark"`) and `toggleMode()`. Wraps the whole
 * app once, outside `AuthProvider`, in `App.jsx` — `Header`'s sun/moon button reads `toggleMode`,
 * and `App.jsx`'s `ThemedApp` maps `isDark` to antd's `theme.darkAlgorithm`/`defaultAlgorithm`.
 *
 * Side effect: on every mode change, sets `<html data-theme="light|dark">` (so `global.css`'s
 * non-antd styles, e.g. `body` background, switch via the same single source of truth instead of
 * relying on `prefers-color-scheme` directly — see web-app/CLAUDE.md §7) and persists the choice
 * to `localStorage` (best-effort; swallows quota/private-mode errors).
 * @param {{children: import("react").ReactNode}} props
 */
export function ThemeProvider({ children }) {
  const [mode, setMode] = useState(readStoredMode);

  useEffect(() => {
    document.documentElement.setAttribute("data-theme", mode);
    try {
      localStorage.setItem(STORAGE_KEY, mode);
    } catch {
      // best-effort persistence only
    }
  }, [mode]);

  const toggleMode = useCallback(() => {
    setMode((current) => (current === "dark" ? "light" : "dark"));
  }, []);

  const value = useMemo(() => ({ mode, isDark: mode === "dark", toggleMode }), [mode, toggleMode]);

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

/**
 * Reads the current theme mode + toggle function. Used by `Header` (toggle button),
 * `Sidebar`/`Header` (choosing which brand-surface colour token to use), and `App.jsx`
 * (mapping to antd's algorithm).
 * @returns {{mode: "light"|"dark", isDark: boolean, toggleMode: () => void}}
 * @throws {Error} If called outside a `ThemeProvider`.
 */
export function useThemeMode() {
  const context = useContext(ThemeContext);
  if (!context) throw new Error("useThemeMode must be used within a ThemeProvider");
  return context;
}
