// Shiki 轻量包装：仅打包常用代码语言，替代 anyview 内部对 "shiki" 全量入口的引用，
// 避免构建产物中出现 emacs-lisp / wolfram / angular-ts 等数百个用不到的语言 chunk。
import { createHighlighterCore, type HighlighterCore } from "shiki/core";
import { createOnigurumaEngine } from "shiki/engine/oniguruma";
import javascript from "shiki/langs/javascript.mjs";
import typescript from "shiki/langs/typescript.mjs";
import jsx from "shiki/langs/jsx.mjs";
import tsx from "shiki/langs/tsx.mjs";
import json from "shiki/langs/json.mjs";
import yaml from "shiki/langs/yaml.mjs";
import python from "shiki/langs/python.mjs";
import go from "shiki/langs/go.mjs";
import rust from "shiki/langs/rust.mjs";
import java from "shiki/langs/java.mjs";
import c from "shiki/langs/c.mjs";
import css from "shiki/langs/css.mjs";
import bash from "shiki/langs/bash.mjs";
import sql from "shiki/langs/sql.mjs";
import dockerfile from "shiki/langs/dockerfile.mjs";
import html from "shiki/langs/html.mjs";

const LANGUAGES: Record<string, unknown> = {
  javascript,
  typescript,
  jsx,
  tsx,
  json,
  yaml,
  python,
  go,
  rust,
  java,
  c,
  css,
  bash,
  sql,
  dockerfile,
  html,
};

export interface ShikiLiteHighlighter {
  codeToHtml(code: string, options: { lang: string; theme: string | Record<string, unknown> }): string;
}

/** 兼容 anyview 使用的 shiki.createHighlighter 接口，仅加载所需语言。 */
export async function createHighlighter(options: {
  themes: Array<string | Record<string, unknown>>;
  langs: string[];
}): Promise<ShikiLiteHighlighter> {
  const langs = options.langs
    .map((lang) => LANGUAGES[lang])
    .filter((lang): lang is NonNullable<typeof lang> => Boolean(lang));
  const core: HighlighterCore = await createHighlighterCore({
    themes: options.themes as never[],
    langs: (langs.length > 0 ? langs : [LANGUAGES.javascript]) as never[],
    engine: createOnigurumaEngine(() => import("shiki/wasm")),
  });
  return {
    codeToHtml(code, opts) {
      return core.codeToHtml(code, opts as never);
    },
  };
}
