import { App as AntApp, ConfigProvider, theme } from "antd";
import viVN from "antd/locale/vi_VN";
import { AuthProvider } from "./context/AuthContext";
import { ThemeProvider, useThemeMode } from "./context/ThemeContext";
import AppRouter from "./router/AppRouter";
import { CANVAS_DARK, CANVAS_LIGHT, PRIMARY_DARK, PRIMARY_LIGHT } from "./theme/brandColors";

/**
 * Wraps `AppRouter` with antd's `ConfigProvider` (Vietnamese locale, and the brand's light/dark
 * token palette mapped from `ThemeContext`'s `isDark`) and `AntApp` (antd's static-method context,
 * required for `message`/`Modal` calls used throughout the app to render correctly) and
 * `AuthProvider`. Split out from `App` only so it can call `useThemeMode()`, which needs to run
 * *inside* `ThemeProvider`.
 */
function ThemedApp() {
  const { isDark } = useThemeMode();

  return (
    <ConfigProvider
      locale={viVN}
      theme={{
        algorithm: isDark ? theme.darkAlgorithm : theme.defaultAlgorithm,
        token: {
          colorPrimary: isDark ? PRIMARY_DARK : PRIMARY_LIGHT,
          colorBgLayout: isDark ? CANVAS_DARK : CANVAS_LIGHT,
        },
      }}
    >
      <AntApp>
        <AuthProvider>
          <AppRouter />
        </AuthProvider>
      </AntApp>
    </ConfigProvider>
  );
}

/**
 * The application root, mounted by `main.jsx`. Sets up `ThemeProvider` (Night Mode state) as the
 * outermost provider so `ThemedApp` can consume it, which in turn sets up antd theming,
 * `AuthProvider`, and the router.
 */
export default function App() {
  return (
    <ThemeProvider>
      <ThemedApp />
    </ThemeProvider>
  );
}
