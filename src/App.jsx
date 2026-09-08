import { App as AntApp, ConfigProvider, theme } from "antd";
import viVN from "antd/locale/vi_VN";
import { AuthProvider } from "./context/AuthContext";
import { ThemeProvider, useThemeMode } from "./context/ThemeContext";
import AppRouter from "./router/AppRouter";
import { CANVAS_DARK, CANVAS_LIGHT, PRIMARY_DARK, PRIMARY_LIGHT } from "./theme/brandColors";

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

export default function App() {
  return (
    <ThemeProvider>
      <ThemedApp />
    </ThemeProvider>
  );
}
