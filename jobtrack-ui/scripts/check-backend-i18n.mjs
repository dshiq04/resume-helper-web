// 后端错误码多语言覆盖检查：
// ErrorCodes 中定义的每个错误码都必须在 messages_*.properties 中存在对应键，
// 避免非中文用户看到回退的中文原文。
import { readFileSync, readdirSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
const errorCodesPath = resolve(
  root,
  "jobtrack-common/src/main/java/com/jobtrack/common/exception/ErrorCodes.java",
);
const i18nDir = resolve(root, "jobtrack-web/src/main/resources/i18n");

const source = readFileSync(errorCodesPath, "utf8");
const codes = new Set(
  [...source.matchAll(/public static final String \w+ = "([^"]+)"/g)].map((match) =>
    match[1].toUpperCase(),
  ),
);

const files = readdirSync(i18nDir).filter(
  (name) => name.startsWith("messages_") && name.endsWith(".properties"),
);
let failed = false;
for (const file of files) {
  const text = readFileSync(resolve(i18nDir, file), "utf8");
  const keys = new Set(
    [...text.matchAll(/^([A-Z0-9_]+)\s*=/gm)].map((match) => match[1]),
  );
  const missing = [...codes].filter((code) => !keys.has(code)).sort();
  if (missing.length > 0) {
    failed = true;
    console.error(`[i18n:backend] ${file} 缺少 ${missing.length} 个错误码翻译：`);
    for (const code of missing) {
      console.error(`  - ${code}`);
    }
  } else {
    console.log(`[i18n:backend] ${file} 覆盖完整 (${codes.size} 个错误码)`);
  }
}
if (failed) {
  process.exit(1);
}
