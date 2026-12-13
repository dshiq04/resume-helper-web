#!/usr/bin/env node
/**
 * i18n 一致性校验：
 *  1. 各语言字典是否缺少简体中文里已有的 key；
 *  2. 源码中 t("...") 直接引用的 key 是否存在于简体中文字典。
 *
 * 用法：npm run i18n:check
 */
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const src = path.join(root, "src");
const read = (file) => fs.readFileSync(path.join(root, file), "utf8");

/** 从源码中截取 `const xxx = { ... }` 对象字面量。 */
function extractBlock(source, marker) {
  const start = source.indexOf(marker);
  if (start < 0) {
    throw new Error(`未找到字典声明: ${marker}`);
  }
  const brace = source.indexOf("{", start);
  let depth = 0;
  let quote = null;
  let escaped = false;
  for (let index = brace; index < source.length; index += 1) {
    const char = source[index];
    if (quote) {
      if (escaped) {
        escaped = false;
      } else if (char === "\\") {
        escaped = true;
      } else if (char === quote) {
        quote = null;
      }
      continue;
    }
    if (char === '"' || char === "'" || char === "`") {
      quote = char;
      continue;
    }
    if (char === "{") depth += 1;
    if (char === "}") {
      depth -= 1;
      if (depth === 0) {
        return source.slice(brace, index + 1);
      }
    }
  }
  throw new Error(`字典未闭合: ${marker}`);
}

function keysOf(block) {
  const keys = new Set();
  const pattern = /["']([^"'\n]+)["']\s*:/g;
  let match;
  while ((match = pattern.exec(block))) {
    keys.add(match[1]);
  }
  return keys;
}

function keysFrom(file, marker) {
  return keysOf(extractBlock(read(file), marker));
}

const i18n = "src/i18n.tsx";
const languages = {
  "zh-CN": [
    keysFrom(i18n, "const zh: Record"),
    keysFrom("src/i18n/admin.ts", "export const adminZh"),
    keysFrom("src/i18n/jobFair.ts", "export const jobFairZh"),
  ],
  "zh-TW": [
    keysFrom("src/i18n/zhTW.ts", "export const zhTW"),
    keysFrom("src/i18n/admin.ts", "export const adminZhTW"),
    keysFrom("src/i18n/jobFair.ts", "export const jobFairZhTW"),
  ],
  en: [
    keysFrom(i18n, "const en: Record"),
    keysFrom("src/i18n/admin.ts", "export const adminEn"),
    keysFrom("src/i18n/jobFair.ts", "export const jobFairEn"),
  ],
  ja: [
    keysFrom("src/i18n/extra.ts", "export const ja"),
    keysFrom("src/i18n/adminJa.ts", "export const adminJa"),
    keysFrom("src/i18n/jobFair.ts", "export const jobFairJa"),
  ],
  ko: [
    keysFrom("src/i18n/extra.ts", "export const ko"),
    keysFrom("src/i18n/adminKo.ts", "export const adminKo"),
    keysFrom("src/i18n/jobFair.ts", "export const jobFairKo"),
  ],
  ru: [
    keysFrom("src/i18n/extra.ts", "export const ru"),
    keysFrom("src/i18n/adminRu.ts", "export const adminRu"),
    keysFrom("src/i18n/jobFair.ts", "export const jobFairRu"),
  ],
};

const merged = Object.fromEntries(
  Object.entries(languages).map(([lang, groups]) => [
    lang,
    groups.reduce((acc, keys) => {
      keys.forEach((key) => acc.add(key));
      return acc;
    }, new Set()),
  ]),
);

const zh = merged["zh-CN"];
let failures = 0;
const update = process.argv.includes("--update");
const baselineFile = path.join(root, "scripts", "i18n-baseline.json");
let baseline = {};
if (!update && fs.existsSync(baselineFile)) {
  try {
    baseline = JSON.parse(fs.readFileSync(baselineFile, "utf8"));
  } catch {
    baseline = {};
  }
}
const nextBaseline = {};

for (const [lang, keys] of Object.entries(merged)) {
  if (lang === "zh-CN") continue;
  const missing = [...zh].filter((key) => !keys.has(key)).sort();
  nextBaseline[lang] = missing;
  const allowed = new Set(baseline[lang] ?? []);
  const fresh = update ? [] : missing.filter((key) => !allowed.has(key));
  if (fresh.length > 0) {
    failures += 1;
    console.warn(`\n[${lang}] 新增 ${fresh.length} 个未翻译 key（基线之外的漂移）:`);
    fresh.slice(0, 40).forEach((key) => console.warn(`  - ${key}`));
    if (fresh.length > 40) {
      console.warn(`  ... 其余 ${fresh.length - 40} 个`);
    }
  }
}

// 扫描源码中 t("literal") 的引用。
function walk(dir, output = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.name === "i18n") continue;
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      walk(full, output);
    } else if (/\.(ts|tsx)$/.test(entry.name)) {
      output.push(full);
    }
  }
  return output;
}

const used = new Set();
for (const file of walk(src)) {
  const text = fs.readFileSync(file, "utf8");
  const pattern = /\bt\(\s*["']([^"']+)["']/g;
  let match;
  while ((match = pattern.exec(text))) {
    used.add(match[1]);
  }
}

const unknown = [...used].filter((key) => !zh.has(key)).sort();
nextBaseline.__unknown = unknown;
const knownUnknown = new Set(baseline.__unknown ?? []);
const freshUnknown = update ? [] : unknown.filter((key) => !knownUnknown.has(key));
if (freshUnknown.length > 0) {
  failures += 1;
  console.warn(`\n源码引用了 ${freshUnknown.length} 个简体中文字典中不存在的新 key:`);
  freshUnknown.slice(0, 60).forEach((key) => console.warn(`  - ${key}`));
  if (freshUnknown.length > 60) {
    console.warn(`  ... 其余 ${freshUnknown.length - 60} 个`);
  }
}

if (update) {
  fs.writeFileSync(baselineFile, `${JSON.stringify(nextBaseline, null, 2)}\n`, "utf8");
  console.log(`i18n 基线已更新: ${path.relative(root, baselineFile)}`);
}

if (failures === 0) {
  console.log(`i18n 校验通过：6 个语言字典共 ${zh.size} 个 key。`);
} else {
  console.warn("\n以上为新增漂移；如确认暂时接受，可运行 npm run i18n:baseline 更新基线。");
  process.exitCode = 1;
}
