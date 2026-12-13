import { useCallback } from "react";
import { useI18n } from "../../i18n";
import { PROFILE_TEXT } from "../../i18n/profile";

/**
 * 简历/个人主页文案翻译：以简体中文原文为 key，按当前语言返回译文。
 * 支持 {name} 占位符替换。
 */
export function useProfileText() {
  const { lang } = useI18n();
  return useCallback(
    (text: string, params?: Record<string, string | number>) => {
      let result = PROFILE_TEXT[lang]?.[text] ?? PROFILE_TEXT["zh-CN"]?.[text] ?? text;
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
