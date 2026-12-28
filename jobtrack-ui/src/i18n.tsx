import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react";
import zhCN from "antd/locale/zh_CN";
import zhTWLocale from "antd/locale/zh_TW";
import enUS from "antd/locale/en_US";
import jaJP from "antd/locale/ja_JP";
import koKR from "antd/locale/ko_KR";
import ruRU from "antd/locale/ru_RU";
import type { Locale } from "antd/es/locale";
import dayjs from "dayjs";
import dayjsZhCn from "dayjs/locale/zh-cn";
import dayjsZhTw from "dayjs/locale/zh-tw";
import dayjsJa from "dayjs/locale/ja";
import dayjsKo from "dayjs/locale/ko";
import dayjsRu from "dayjs/locale/ru";
// 语言包按语言拆分在 src/i18n/locales/*.ts 中：简体中文作为默认语言与回退静态引入，
// 其余语言在切换时按需动态 import()，避免全部字典打进首屏主包。
import zhCNDictionary from "./i18n/locales/zh-CN";

// Vite 8 会移除仅副作用形式的 dayjs locale 导入，这里显式注册。
dayjs.locale(dayjsZhCn);
dayjs.locale(dayjsZhTw);
dayjs.locale(dayjsJa);
dayjs.locale(dayjsKo);
dayjs.locale(dayjsRu);

const DAYJS_LOCALE_DATA: Record<string, unknown> = {
  "zh-cn": dayjsZhCn,
  "zh-tw": dayjsZhTw,
  ja: dayjsJa,
  ko: dayjsKo,
  ru: dayjsRu,
};

export type Lang = "zh-CN" | "zh-TW" | "en" | "ja" | "ko" | "ru";

type Dictionary = Record<string, string>;

const LOCALE_LOADERS: Record<Exclude<Lang, "zh-CN">, () => Promise<Dictionary>> = {
  "zh-TW": () => import("./i18n/locales/zh-TW").then((module) => module.default),
  en: () => import("./i18n/locales/en").then((module) => module.default),
  ja: () => import("./i18n/locales/ja").then((module) => module.default),
  ko: () => import("./i18n/locales/ko").then((module) => module.default),
  ru: () => import("./i18n/locales/ru").then((module) => module.default),
};

/** Vite 8 对部分 CommonJS 语言包会多包一层 default，这里统一解包。 */
const normalizeAntdLocale = (locale: unknown): Locale => {
  const value = locale as { default?: Locale };
  return (value?.default ?? value) as Locale;
};

const ANTD_LOCALES: Record<Lang, Locale> = {
  "zh-CN": normalizeAntdLocale(zhCN),
  "zh-TW": normalizeAntdLocale(zhTWLocale),
  en: normalizeAntdLocale(enUS),
  ja: normalizeAntdLocale(jaJP),
  ko: normalizeAntdLocale(koKR),
  ru: normalizeAntdLocale(ruRU),
};

const DAYJS_LOCALES: Record<Lang, string> = {
  "zh-CN": "zh-cn",
  "zh-TW": "zh-tw",
  en: "en",
  ja: "ja",
  ko: "ko",
  ru: "ru",
};

/**
 * Vite 开发环境会把预构建的 antd 与业务代码拆成两份 dayjs 实例。
 * 这里把同一份 locale 数据注册到预构建实例上，避免日期组件仍显示英文。
 * 生产构建只有一份实例，不会执行这段逻辑。
 */
async function syncDevDayjsLocale(locale: string) {
  if (!import.meta.env.DEV || locale === "en") {
    return;
  }
  const data = DAYJS_LOCALE_DATA[locale];
  if (!data) {
    return;
  }
  try {
    const devDayjsPath = "/node_modules/.vite/deps/dayjs.js";
    const dayjsModule = await import(/* @vite-ignore */ devDayjsPath);
    dayjsModule.default.locale(data);
  } catch {
    // 开发环境路径不可用时忽略，不影响生产构建。
  }
}

export const LANGUAGES: { value: Lang; label: string }[] = [
  { value: "zh-CN", label: "简体中文" },
  { value: "zh-TW", label: "繁體中文" },
  { value: "en", label: "English" },
  { value: "ja", label: "日本語" },
  { value: "ko", label: "한국어" },
  { value: "ru", label: "Русский" },
];

function isLang(value: string | null): value is Lang {
  return value === "zh-CN" || value === "zh-TW"
    || value === "en" || value === "ja" || value === "ko" || value === "ru";
}

const DEFAULT_LANG: Lang = (() => {
  const value = import.meta.env.VITE_APP_DEFAULT_LANGUAGE;
  return isLang(value) ? value : "zh-CN";
})();

interface I18nValue {
  lang: Lang;
  setLang: (lang: Lang) => void;
  t: (key: string, params?: Record<string, string | number>) => string;
  antdLocale: Locale;
}

const I18nContext = createContext<I18nValue | null>(null);
const LANG_KEY = "jobtrack.lang";

export function I18nProvider({ children }: { children: ReactNode }) {
  const [lang, setLangState] = useState<Lang>(() => {
    const saved = localStorage.getItem(LANG_KEY);
    return isLang(saved) ? saved : DEFAULT_LANG;
  });
  const [loaded, setLoaded] = useState<{ lang: Lang; dict: Dictionary }>({
    lang: "zh-CN",
    dict: zhCNDictionary,
  });

  useEffect(() => {
    localStorage.setItem(LANG_KEY, lang);
    document.documentElement.lang = lang;
    // Ant Design 的日期组件依赖 dayjs locale，切换语言时同步更新。
    dayjs.locale(DAYJS_LOCALES[lang]);
    void syncDevDayjsLocale(DAYJS_LOCALES[lang]);
  }, [lang]);

  useEffect(() => {
    if (lang === "zh-CN") {
      setLoaded({ lang: "zh-CN", dict: zhCNDictionary });
      return;
    }
    let cancelled = false;
    LOCALE_LOADERS[lang]()
      .then((dict) => {
        if (!cancelled) {
          setLoaded({ lang, dict });
        }
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [lang]);

  const setLang = useCallback((value: Lang) => setLangState(value), []);

  // 新语言包尚未加载完成时先用简体中文回退，加载完成后自动刷新。
  const dict = loaded.lang === lang ? loaded.dict : zhCNDictionary;

  const t = useCallback(
    (key: string, params?: Record<string, string | number>) => {
      let text = dict[key] ?? zhCNDictionary[key] ?? key;
      if (params) {
        for (const [name, value] of Object.entries(params)) {
          text = text.replace(new RegExp(`\\{${name}\\}`, "g"), String(value));
        }
      }
      return text;
    },
    [dict],
  );

  const value = useMemo<I18nValue>(
    () => ({ lang, setLang, t, antdLocale: ANTD_LOCALES[lang] }),
    [lang, setLang, t],
  );

  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
}

export function useI18n() {
  const value = useContext(I18nContext);
  if (!value) {
    throw new Error("useI18n must be used inside I18nProvider");
  }
  return value;
}
