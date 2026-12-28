import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";
import { LOCALE_KEY } from "../shared/constants";
import type { Locale, Translator } from "../shared/types";
import { MESSAGES } from "./messages";

export const SUPPORTED_LOCALES: Locale[] = ["zh-CN", "zh-TW", "en", "ja", "ko", "ru"];

export const LOCALE_LABELS: Record<Locale, string> = {
  "zh-CN": "简体中文",
  "zh-TW": "繁體中文",
  en: "English",
  ja: "日本語",
  ko: "한국어",
  ru: "Русский",
};

export function normalizeLocale(input: unknown): Locale | "" {
  const raw = String(input || "").trim().replace(/_/g, "-").toLowerCase();
  if (!raw) return "";
  if (raw.startsWith("zh")) {
    return raw.includes("tw") || raw.includes("hk") || raw.includes("mo") || raw.includes("hant")
      ? "zh-TW"
      : "zh-CN";
  }
  if (raw.startsWith("en")) return "en";
  if (raw.startsWith("ja")) return "ja";
  if (raw.startsWith("ko")) return "ko";
  if (raw.startsWith("ru")) return "ru";
  return "";
}

function readLocalLocale(): Locale | "" {
  try {
    return normalizeLocale(localStorage.getItem(LOCALE_KEY));
  } catch {
    return "";
  }
}

function detectLocale(): Locale {
  const saved = readLocalLocale();
  if (saved) return saved;
  const browser = navigator.language || (navigator.languages && navigator.languages[0]) || "";
  return normalizeLocale(browser) || "zh-CN";
}

interface I18nContextValue {
  locale: Locale;
  t: Translator;
  setLocale: (locale: string) => Promise<Locale>;
  supported: Locale[];
}

const I18nContext = createContext<I18nContextValue | null>(null);

export function I18nProvider({ children }: { children: ReactNode }) {
  const [locale, setLocaleState] = useState<Locale>(detectLocale);
  const hasLocalLocale = useRef(Boolean(readLocalLocale()));

  useEffect(() => {
    if (hasLocalLocale.current) return;
    let cancelled = false;
    void chrome.storage.local
      .get(LOCALE_KEY)
      .then((stored) => {
        if (cancelled) return;
        const saved = normalizeLocale(stored[LOCALE_KEY]);
        if (saved) setLocaleState(saved);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    document.documentElement.lang = locale;
  }, [locale]);

  const setLocale = useCallback(async (next: string): Promise<Locale> => {
    const normalized = normalizeLocale(next);
    if (!normalized) return locale;
    hasLocalLocale.current = true;
    setLocaleState(normalized);
    try {
      localStorage.setItem(LOCALE_KEY, normalized);
    } catch {
      // 忽略 localStorage 不可用的情况。
    }
    try {
      await chrome.storage.local.set({ [LOCALE_KEY]: normalized });
    } catch {
      // 忽略存储异常。
    }
    return normalized;
  }, [locale]);

  const t = useCallback<Translator>((key, vars) => {
    const dict = MESSAGES[locale] || MESSAGES["zh-CN"];
    let text = dict[key] ?? MESSAGES["zh-CN"][key] ?? key;
    if (vars) {
      for (const [name, value] of Object.entries(vars)) {
        text = text.split(`{${name}}`).join(String(value));
      }
    }
    return text;
  }, [locale]);

  const value = useMemo<I18nContextValue>(
    () => ({ locale, t, setLocale, supported: SUPPORTED_LOCALES }),
    [locale, t, setLocale],
  );

  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
}

export function useI18n(): I18nContextValue {
  const context = useContext(I18nContext);
  if (!context) {
    throw new Error("useI18n must be used within I18nProvider");
  }
  return context;
}

export function useDocumentTitle(key: string): void {
  const { t } = useI18n();
  useEffect(() => {
    document.title = t(key);
  }, [t, key]);
}
