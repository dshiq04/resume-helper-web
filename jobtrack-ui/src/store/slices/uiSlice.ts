import { createSlice, type PayloadAction } from "@reduxjs/toolkit";
import type { ThemeMode, UiStyle } from "../../theme";

interface UiState {
  themeMode: ThemeMode;
  uiStyle: UiStyle;
  sidebarCollapsed: boolean;
}

const THEME_KEY = "jobtrack.theme";
const STYLE_KEY = "jobtrack.uiStyle";
const SIDEBAR_KEY = "jobtrack.sidebar";

function initialTheme(): ThemeMode {
  const saved = localStorage.getItem(THEME_KEY);
  if (saved === "light" || saved === "dark") return saved;
  return window.matchMedia?.("(prefers-color-scheme: dark)").matches ? "dark" : "light";
}

function initialStyle(): UiStyle {
  const saved = localStorage.getItem(STYLE_KEY);
  if (saved === "classic" || saved === "modern") return saved;
  return "classic";
}

const initialState: UiState = {
  themeMode: initialTheme(),
  uiStyle: initialStyle(),
  sidebarCollapsed: localStorage.getItem(SIDEBAR_KEY) === "1",
};

const uiSlice = createSlice({
  name: "ui",
  initialState,
  reducers: {
    setTheme(state, action: PayloadAction<ThemeMode>) {
      state.themeMode = action.payload;
      localStorage.setItem(THEME_KEY, action.payload);
      document.documentElement.dataset.theme = action.payload;
    },
    toggleTheme(state) {
      const next: ThemeMode = state.themeMode === "light" ? "dark" : "light";
      state.themeMode = next;
      localStorage.setItem(THEME_KEY, next);
      document.documentElement.dataset.theme = next;
    },
    setUiStyle(state, action: PayloadAction<UiStyle>) {
      state.uiStyle = action.payload;
      localStorage.setItem(STYLE_KEY, action.payload);
      document.documentElement.dataset.ui = action.payload;
    },
    setSidebarCollapsed(state, action: PayloadAction<boolean>) {
      state.sidebarCollapsed = action.payload;
      localStorage.setItem(SIDEBAR_KEY, action.payload ? "1" : "0");
    },
  },
});

export const { setTheme, toggleTheme, setUiStyle, setSidebarCollapsed } = uiSlice.actions;
export default uiSlice.reducer;
