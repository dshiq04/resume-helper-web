import type { ReactNode } from "react";
import { App as AntdApp, ConfigProvider, type ThemeConfig } from "antd";
import zhCN from "antd/locale/zh_CN";
import zhTW from "antd/locale/zh_TW";
import enUS from "antd/locale/en_US";
import jaJP from "antd/locale/ja_JP";
import koKR from "antd/locale/ko_KR";
import ruRU from "antd/locale/ru_RU";
import { I18nProvider, useI18n } from "../i18n";
import type { Locale } from "./types";

const ANTD_LOCALES: Record<Locale, typeof zhCN> = {
  "zh-CN": zhCN,
  "zh-TW": zhTW,
  en: enUS,
  ja: jaJP,
  ko: koKR,
  ru: ruRU,
};

const theme: ThemeConfig = {
  token: {
    colorPrimary: "#4f46e5",
    colorInfo: "#4f46e5",
    colorSuccess: "#1f9d63",
    colorError: "#d84a4a",
    colorWarning: "#d28a2f",
    borderRadius: 10,
    fontFamily: '"Inter", "SF Pro Text", "Segoe UI", "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", sans-serif',
    fontSize: 12.5,
  },
  components: {
    Button: {
      controlHeight: 36,
      fontWeight: 500,
    },
    Input: {
      controlHeight: 38,
    },
    Card: {
      paddingLG: 16,
    },
  },
};

function LocaleConfig({ children }: { children: ReactNode }) {
  const { locale } = useI18n();
  return (
    <ConfigProvider locale={ANTD_LOCALES[locale]} theme={theme}>
      <AntdApp>{children}</AntdApp>
    </ConfigProvider>
  );
}

export function ExtensionProviders({ children }: { children: ReactNode }) {
  return (
    <I18nProvider>
      <LocaleConfig>{children}</LocaleConfig>
    </I18nProvider>
  );
}
