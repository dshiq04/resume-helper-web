import { theme as antdTheme, type ThemeConfig } from "antd";

export type ThemeMode = "light" | "dark";
/** UI 风格：classic 为默认的暖色编辑风，modern 为克制的产品化界面。 */
export type UiStyle = "classic" | "modern";

const FONT_CLASSIC =
  '"Inter", "SF Pro Text", "Segoe UI", "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", sans-serif';
const FONT_MODERN =
  '"Inter", "SF Pro Text", -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", "Noto Sans SC", sans-serif';

export function createTheme(mode: ThemeMode, style: UiStyle = "classic"): ThemeConfig {
  const dark = mode === "dark";
  if (style === "modern") {
    return modernTheme(dark);
  }
  return classicTheme(dark);
}

function classicTheme(dark: boolean): ThemeConfig {
  return {
    algorithm: dark ? antdTheme.darkAlgorithm : antdTheme.defaultAlgorithm,
    token: {
      colorPrimary: dark ? "#a5a3ff" : "#4f46e5",
      colorInfo: dark ? "#a5a3ff" : "#4f46e5",
      colorSuccess: dark ? "#7fd6a4" : "#1f9d63",
      colorWarning: dark ? "#e7b96f" : "#d28a2f",
      colorError: dark ? "#ff8b8b" : "#d84a4a",
      colorTextBase: dark ? "#ececf3" : "#16161d",
      colorBgBase: dark ? "#16161d" : "#ffffff",
      colorBgLayout: dark ? "#0c0c11" : "#f6f7fb",
      colorBgContainer: dark ? "#16161d" : "#ffffff",
      colorBorder: dark ? "#2a2a35" : "#e5e7ef",
      colorBorderSecondary: dark ? "#22222c" : "#eef0f5",
      borderRadius: 10,
      controlHeight: 36,
      fontFamily: FONT_CLASSIC,
      fontSize: 13,
      boxShadow: dark
        ? "0 12px 36px rgba(0, 0, 0, 0.42)"
        : "0 1px 2px rgba(22, 22, 29, 0.04), 0 12px 32px rgba(22, 22, 29, 0.06)",
    },
    components: {
      Button: {
        borderRadius: 9,
        primaryShadow: "none",
        defaultShadow: "none",
        fontWeight: 550,
        controlHeight: 36,
      },
      Card: { borderRadiusLG: 14, paddingLG: 22 },
      Input: { borderRadius: 9, controlHeight: 36 },
      InputNumber: { borderRadius: 9, controlHeight: 36 },
      Select: { borderRadius: 9, controlHeight: 36 },
      DatePicker: { borderRadius: 9, controlHeight: 36 },
      Table: {
        headerBg: "transparent",
        headerColor: dark ? "#9a9aa8" : "#6b7280",
        headerSplitColor: "transparent",
        rowHoverBg: dark ? "#1d1d26" : "#f8f9fd",
        borderColor: dark ? "#232330" : "#eef0f5",
        cellPaddingBlock: 13,
        borderRadius: 12,
      },
      Menu: { itemBorderRadius: 9 },
      Modal: { borderRadiusLG: 16 },
      Drawer: { colorBgElevated: dark ? "#141419" : "#ffffff" },
      Tabs: { itemSelectedColor: dark ? "#a5a3ff" : "#4f46e5" },
      Segmented: {
        itemSelectedBg: dark ? "#262633" : "#ffffff",
        trackBg: dark ? "#1b1b24" : "#f0f1f7",
        borderRadius: 9,
      },
      Popover: { borderRadiusLG: 12 },
      Popconfirm: { borderRadiusLG: 12 },
    },
  };
}

function modernTheme(dark: boolean): ThemeConfig {
  return {
    algorithm: dark ? antdTheme.darkAlgorithm : antdTheme.defaultAlgorithm,
    token: {
      colorPrimary: dark ? "#60a5fa" : "#2563eb",
      colorInfo: dark ? "#60a5fa" : "#2563eb",
      colorSuccess: dark ? "#34d399" : "#059669",
      colorWarning: dark ? "#fbbf24" : "#d97706",
      colorError: dark ? "#f87171" : "#dc2626",
      colorTextBase: dark ? "#e5e7eb" : "#111827",
      colorTextSecondary: dark ? "#9ca3af" : "#4b5563",
      colorBgBase: dark ? "#0b0c0e" : "#ffffff",
      colorBgLayout: dark ? "#0e0f12" : "#f6f7f8",
      colorBgContainer: dark ? "#15161a" : "#ffffff",
      colorBorder: dark ? "#2a2c32" : "#e5e7eb",
      colorBorderSecondary: dark ? "#202227" : "#eef0f2",
      borderRadius: 6,
      borderRadiusLG: 8,
      controlHeight: 34,
      fontFamily: FONT_MODERN,
      fontSize: 13,
      boxShadow: dark
        ? "0 8px 24px rgba(0, 0, 0, 0.35)"
        : "0 1px 2px rgba(16, 24, 40, 0.05)",
    },
    components: {
      Button: {
        borderRadius: 6,
        primaryShadow: "none",
        defaultShadow: "none",
        fontWeight: 500,
        controlHeight: 34,
      },
      Card: { borderRadiusLG: 8, paddingLG: 18 },
      Input: { borderRadius: 6, controlHeight: 34 },
      InputNumber: { borderRadius: 6, controlHeight: 34 },
      Select: { borderRadius: 6, controlHeight: 34 },
      DatePicker: { borderRadius: 6, controlHeight: 34 },
      Table: {
        headerBg: dark ? "#17181c" : "#f9fafb",
        headerColor: dark ? "#9ca3af" : "#6b7280",
        headerSplitColor: "transparent",
        rowHoverBg: dark ? "#191b20" : "#f8fafc",
        borderColor: dark ? "#26282e" : "#eef0f2",
        cellPaddingBlock: 10,
        borderRadius: 6,
      },
      Menu: {
        itemBorderRadius: 5,
        itemHeight: 36,
        itemSelectedBg: dark ? "#1f2937" : "#eef4ff",
        itemSelectedColor: dark ? "#93c5fd" : "#1d4ed8",
      },
      Modal: { borderRadiusLG: 10 },
      Drawer: { colorBgElevated: dark ? "#111215" : "#ffffff" },
      Tabs: { itemSelectedColor: dark ? "#93c5fd" : "#1d4ed8" },
      Segmented: {
        itemSelectedBg: dark ? "#24262c" : "#ffffff",
        trackBg: dark ? "#17181c" : "#f1f3f5",
        borderRadius: 6,
      },
      Popover: { borderRadiusLG: 8 },
      Popconfirm: { borderRadiusLG: 8 },
    },
  };
}
