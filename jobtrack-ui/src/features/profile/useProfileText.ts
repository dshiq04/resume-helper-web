import { useCallback } from "react";
import { useI18n, type Lang } from "../../i18n";
import zhTW from "../../i18n/profile/zh-TW";
import en from "../../i18n/profile/en";
import ja from "../../i18n/profile/ja";
import ko from "../../i18n/profile/ko";
import ru from "../../i18n/profile/ru";

/** 按语言拆分的简历字段文案；简体中文以原文作为 key，无需翻译表。 */
const PROFILE_TEXT: Partial<Record<Lang, Record<string, string>>> = {
  "zh-TW": zhTW,
  en,
  ja,
  ko,
  ru,
};

/**
 * 简历/个人主页文案翻译：以简体中文原文为 key，按当前语言返回译文。
 * 支持 {name} 占位符替换。
 */
export function useProfileText() {
  const { lang } = useI18n();
  return useCallback(
    (text: string, params?: Record<string, string | number>) => {
      let result = PROFILE_TEXT[lang]?.[text] ?? text;
      if (params) {
        for (const [name, value] of Object.entries(params)) {
          result = result.replace(new RegExp(`\\{${name}\\}`, "g"), String(value));
        }
      }
      return result;
    },
    [lang],
  );
}
