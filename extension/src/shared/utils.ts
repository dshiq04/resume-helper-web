import { DEFAULT_PORT } from "./constants";
import type { Category, EntryDraft, ServerProfile, Translator } from "./types";

export function normalizeHost(value: string): string {
  let base = String(value || "").trim();
  base = base
    .replace(/^[a-z][a-z0-9+.-]*:\/\//i, "")
    .replace(/\/.*$/, "")
    .replace(/:\d+$/, "");
  return base;
}

export function parsePortValue(value: unknown): string {
  const text = String(value ?? "").trim();
  if (!/^\d+$/.test(text)) return "";
  const num = Number(text);
  return num >= 1 && num <= 65535 ? String(num) : "";
}

export function normalizeServer(host: string, port: string | number): string {
  const base = normalizeHost(host) || "127.0.0.1";
  const value = parsePortValue(port) || String(port || "").trim() || DEFAULT_PORT;
  return `http://${base}:${value}`;
}

export function parseServer(url: string): { host: string; port: string } {
  try {
    const parsed = new URL(url);
    return {
      host: parsed.hostname,
      port: parsed.port || DEFAULT_PORT,
    };
  } catch {
    return { host: "127.0.0.1", port: DEFAULT_PORT };
  }
}

export function newRequestId(): string {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, "0")).join("");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}`
    + `-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

export function newEnvId(): string {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  return `env-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

/** 把后端返回的头像地址转换为可加载的完整地址：相对路径按当前服务器地址拼接。 */
export function resolveAssetUrl(serverUrl: string | undefined, assetUrl: string | null | undefined): string {
  const value = String(assetUrl || "").trim();
  if (!value) return "";
  if (/^(https?:)?\/\//i.test(value) || value.startsWith("data:") || value.startsWith("blob:")) {
    return value;
  }
  const base = String(serverUrl || "").replace(/\/+$/, "");
  if (!base) return value;
  return value.startsWith("/") ? `${base}${value}` : `${base}/${value}`;
}

export function serverYearFrom(value: unknown): number | null {
  const match = /^(\d{4})/.exec(String(value || ""));
  if (!match) return null;
  const year = Number(match[1]);
  return Number.isInteger(year) && year > 0 ? year : null;
}

export function guessCompany(title: string): string {
  if (!title) return "";
  const cleaned = title
    .replace(/招聘|校园招聘|社会招聘|职位详情|岗位详情|官网/gi, " ")
    .split(/[|｜\-–—·•_]/)
    .map((part) => part.trim())
    .filter(Boolean)[0];
  if (!cleaned) return "";
  return cleaned.length > 40 ? cleaned.slice(0, 40) : cleaned;
}

export function isAppUrl(url: string, serverUrl: string): boolean {
  if (!url) return false;
  try {
    const parsed = new URL(url);
    if ((parsed.hostname === "127.0.0.1" || parsed.hostname === "localhost")
        && parsed.port === "5173") {
      return true;
    }
    return parsed.origin === new URL(serverUrl).origin;
  } catch {
    return false;
  }
}

export function scopeLabel(scope: string | undefined, t: Translator): string {
  if (scope === "read") return t("popup.scopeRead");
  if (scope === "write") return t("popup.scopeWrite");
  return t("popup.scopeReadwrite");
}

/** 解析环境列表存储，返回 null 表示还没有初始化过环境列表。 */
export function normalizeProfiles(raw: unknown): ServerProfile[] | null {
  if (!Array.isArray(raw)) return null;
  return raw
    .map((item): ServerProfile | null => {
      if (!item || typeof item !== "object") return null;
      const record = item as Record<string, unknown>;
      const name = String(record.name || "").trim();
      const host = normalizeHost(String(record.host || ""));
      const port = parsePortValue(record.port) || DEFAULT_PORT;
      if (!name || !host) return null;
      return { id: String(record.id || newEnvId()), name, host, port };
    })
    .filter((item): item is ServerProfile => Boolean(item));
}

export const CATEGORIES: Category[] = ["spring", "autumn", "internship", "social"];

export function normalizeDraft(value: unknown): EntryDraft | null {
  if (!value || typeof value !== "object") return null;
  const record = value as Record<string, unknown>;
  const category = typeof record.category === "string" && CATEGORIES.includes(record.category as Category)
    ? (record.category as Category)
    : "spring";
  return {
    company: typeof record.company === "string" ? record.company : "",
    link: typeof record.link === "string" ? record.link : "",
    category,
  };
}
