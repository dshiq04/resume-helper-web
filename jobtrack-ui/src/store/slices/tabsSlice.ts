import { createSlice, type PayloadAction } from "@reduxjs/toolkit";

export interface PageTab {
  path: string;
  labelKey: string;
  closable: boolean;
}

interface TabsState {
  tabs: PageTab[];
  active: string;
}

const STORAGE_KEY = "jobtrack.tabs";

function initialTabs(): PageTab[] {
  const defaultTabs = (): PageTab[] => [{ path: "/dashboard", labelKey: "nav.overview", closable: false }];
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw) as PageTab[];
      if (Array.isArray(parsed) && parsed.length > 0) {
        // 旧会话可能存有以 "/" 为默认页的页签，迁移到 /dashboard。
        return parsed
          .map((tab) => (tab.path === "/" ? { ...tab, path: "/dashboard", labelKey: "nav.overview" } : tab))
          .filter((tab, index, list) => list.findIndex((item) => item.path === tab.path) === index);
      }
    }
  } catch {
    // 忽略损坏的会话缓存。
  }
  return defaultTabs();
}

const initialState: TabsState = {
  tabs: initialTabs(),
  active: "/dashboard",
};

const tabsSlice = createSlice({
  name: "tabs",
  initialState,
  reducers: {
    syncRoute(state, action: PayloadAction<PageTab>) {
      const tab = action.payload;
      state.active = tab.path;
      if (!state.tabs.some((item) => item.path === tab.path)) {
        state.tabs.push(tab);
      }
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(state.tabs));
    },
    closeTab(state, action: PayloadAction<string>) {
      const path = action.payload;
      const target = state.tabs.find((item) => item.path === path);
      if (!target || !target.closable) {
        return;
      }
      state.tabs = state.tabs.filter((item) => item.path !== path);
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(state.tabs));
    },
    closeAllTabs(state) {
      state.tabs = state.tabs.filter((item) => !item.closable);
      if (state.tabs.length === 0) {
        state.tabs = [{ path: "/dashboard", labelKey: "nav.overview", closable: false }];
      }
      state.active = state.tabs[0].path;
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(state.tabs));
    },
    setActive(state, action: PayloadAction<string>) {
      state.active = action.payload;
    },
    resetTabs(state) {
      state.tabs = [{ path: "/dashboard", labelKey: "nav.overview", closable: false }];
      state.active = "/dashboard";
      sessionStorage.removeItem(STORAGE_KEY);
    },
  },
});

export const { syncRoute, closeTab, closeAllTabs, setActive, resetTabs } = tabsSlice.actions;
export default tabsSlice.reducer;
