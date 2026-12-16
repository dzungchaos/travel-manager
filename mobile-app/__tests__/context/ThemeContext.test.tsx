import React from "react";
import { Text } from "react-native";
import { render, screen } from "@testing-library/react-native";
import { ThemeProvider, useThemeContext } from "../../src/context/ThemeContext";
import { createInMemoryPreferences } from "../../src/storage/preferenceStorage";

// Untyped on purpose: React Native 0.87+ returns null from useColorScheme(), which older types
// don't allow. The real module's property descriptors are copied, so its lazy getters stay lazy.
const mockUseColorScheme = jest.fn();

jest.mock("react-native", () => {
  const actual = jest.requireActual("react-native");
  const mocked = Object.defineProperties({}, Object.getOwnPropertyDescriptors(actual));
  return Object.defineProperty(mocked, "useColorScheme", {
    value: () => mockUseColorScheme(),
    enumerable: true,
  });
});

// ThemeContext imports AsyncStorage, whose native module doesn't exist under Jest.
jest.mock("@react-native-async-storage/async-storage", () =>
  require("@react-native-async-storage/async-storage/jest/async-storage-mock")
);

function ThemeProbe() {
  const { paperTheme } = useThemeContext();
  return <Text testID="theme">{paperTheme.dark ? "dark" : "light"}</Text>;
}

describe("ThemeProvider in system mode", () => {
  it.each([
    ["dark", "dark"],
    ["light", "light"],
    [null, "light"],
  ])("gives the %s system scheme the %s theme", async (scheme, expected) => {
    mockUseColorScheme.mockReturnValue(scheme);

    await render(
      <ThemeProvider storage={createInMemoryPreferences()}>
        <ThemeProbe />
      </ThemeProvider>
    );

    expect(screen.getByTestId("theme")).toHaveTextContent(expected);
  });
});
