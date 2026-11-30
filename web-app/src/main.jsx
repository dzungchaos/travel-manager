import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import App from "./App.jsx";
import "./styles/global.css";

// Vite/React entry point. StrictMode is intentionally on — it double-invokes effects in dev,
// which is exactly what surfaced the refresh-token race documented in AuthContext.jsx/
// axiosClient.js (see README.md's "Bảo mật token" verification note) and is the reason
// AbortController/`cancelled`-flag cleanup was added to this app's data-fetching effects.
createRoot(document.getElementById("root")).render(
  <StrictMode>
    <App />
  </StrictMode>
);
