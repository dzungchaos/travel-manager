import "@testing-library/jest-dom/vitest";

// jsdom doesn't implement matchMedia — antd's responsive breakpoint hooks (Layout.Sider,
// Grid) call it on mount, so every test that renders antd components needs this stub.
if (typeof window !== "undefined" && !window.matchMedia) {
  window.matchMedia = (query) => ({
    matches: false,
    media: query,
    onchange: null,
    addListener: () => {},
    removeListener: () => {},
    addEventListener: () => {},
    removeEventListener: () => {},
    dispatchEvent: () => false,
  });
}
