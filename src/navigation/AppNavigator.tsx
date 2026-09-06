import React from "react";
import { NavigationContainer, type Theme } from "@react-navigation/native";
import { useAuth } from "../hooks/useAuth";
import LoadingSpinner from "../components/common/LoadingSpinner";
import AuthNavigator from "./AuthNavigator";
import MainNavigator from "./MainNavigator";

interface AppNavigatorProps {
  /** Passed in rather than read from context here so this stays a plain presentational shell —
   * App.tsx owns the theme wiring for both navigation and react-native-paper in one place. */
  theme: Theme;
}

export default function AppNavigator({ theme }: AppNavigatorProps) {
  const { isAuthenticated, isLoading } = useAuth();

  if (isLoading) {
    return <LoadingSpinner />;
  }

  return (
    <NavigationContainer theme={theme}>
      {isAuthenticated ? <MainNavigator /> : <AuthNavigator />}
    </NavigationContainer>
  );
}
