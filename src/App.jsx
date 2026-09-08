import { App as AntApp, ConfigProvider, theme } from "antd";
import viVN from "antd/locale/vi_VN";
import { AuthProvider } from "./context/AuthContext";
import { ThemeProvider, useThemeMode } from "./context/ThemeContext";
import AppRouter from "./router/AppRouter";

// "Xanh cốm" (young-rice green) as the app's primary brand colour — kept in sync with the
// same seed used by mobile-app/src/theme/palette.ts so both platforms read as one brand.
const COM_GREEN = "#6E9B4E";

function ThemedApp() {
  const { isDark } = useThemeMode();

  return (
    <ConfigProvider
      locale={viVN}
      theme={{
        algorithm: isDark ? theme.darkAlgorithm : theme.defaultAlgorithm,
        token: { colorPrimary: COM_GREEN },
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
