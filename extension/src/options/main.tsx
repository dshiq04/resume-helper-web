import { createRoot } from "react-dom/client";
import { BrowserRouter, Route, Routes } from "react-router-dom";
import "../styles/global.scss";
import "../styles/options.scss";
import { ExtensionProviders } from "../shared/providers";
import { OptionsApp } from "./OptionsApp";

const container = document.getElementById("root");
if (!container) {
  throw new Error("Root container not found");
}

createRoot(container).render(
  <ExtensionProviders>
    <BrowserRouter>
      <Routes>
        <Route path="*" element={<OptionsApp />} />
      </Routes>
    </BrowserRouter>
  </ExtensionProviders>,
);
