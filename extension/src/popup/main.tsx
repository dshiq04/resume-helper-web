import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import "../styles/global.scss";
import "../styles/popup.scss";
import { ExtensionProviders } from "../shared/providers";
import { PopupApp } from "./PopupApp";

const container = document.getElementById("root");
if (!container) {
  throw new Error("Root container not found");
}

createRoot(container).render(
  <ExtensionProviders>
    <MemoryRouter initialEntries={["/"]}>
      <PopupApp />
    </MemoryRouter>
  </ExtensionProviders>,
);
