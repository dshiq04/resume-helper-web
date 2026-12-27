import axios, { type AxiosRequestConfig } from "axios";
import { v4 as uuidv4 } from "uuid";

const TOKEN_KEY = "jobtrack.token";
// 与 i18n.tsx 的 LANG_KEY 一致：语言选择持久化在 localStorage。
const LANG_KEY = "jobtrack.lang";

/** 防重复提交的请求标识请求头：写请求由拦截器自动补一个 UUID。 */
export const REQUEST_ID_HEADER = "X-Request-Id";

const API_BASE = (import.meta.env.VITE_API_BASE_URL || "/api").replace(/\/+$/, "");

/** 拼接 API 地址（用于 EventSource 等无法走 axios 的场景）。 */
export function apiUrl(path: string) {
  const normalized = path.startsWith("/") ? path : `/${path}`;
  return `${API_BASE}${normalized}`;
}

/** OAuth 授权服务器端点地址（/oauth2/authorize、/oauth2/token 等），与 REST API 同源或同一后端。 */
export function oauthUrl(path: string) {
  const normalized = path.startsWith("/") ? path : `/${path}`;
  if (/^https?:\/\//i.test(API_BASE)) {
    return `${API_BASE.replace(/\/api\/?$/i, "")}${normalized}`;
  }
  return normalized;
}

const http = axios.create({
  baseURL: API_BASE,
  timeout: 30_000,
  headers: { Accept: "application/json" },
});

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) {
    config.headers.set("Authorization", `Bearer ${token}`);
  }
  // 把当前界面语言传给后端：后端按它翻译错误提示（Accept-Language）。
  const lang = localStorage.getItem(LANG_KEY);
  if (lang) {
    config.headers.set("Accept-Language", lang);
  }
  // 所有请求统一携带 UUID 请求标识：
  // 写请求用于后端幂等去重；读/删请求写入 Redis 做 10 分钟频次统计，
  // 同一标识连续出现 5 次及以上会被判定为请求过于频繁（429）。
  // 调用方可在 headers 中显式传入同一个 UUID（例如表单打开时生成），此处不覆盖。
  if (!config.headers.has(REQUEST_ID_HEADER)) {
    config.headers.set(REQUEST_ID_HEADER, uuidv4());
  }
  return config;
});

/** 后端统一响应结构：成功 code=200，失败为 HTTP 错误码。 */
interface ApiResult<T> {
  code: number;
  message: string;
  /** 稳定的业务错误码；成功或不涉及分支处理时不返回。 */
  errorCode?: string;
  data?: T;
}

export class ApiError extends Error {
  status: number;
  code?: string;

  constructor(message: string, status: number, code?: string) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
  }
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY) ?? "";
}

export function setToken(token: string) {
  localStorage.setItem(TOKEN_KEY, token);
}

/** 解析登录 JWT 的过期时间戳（毫秒）；不是可解析的 JWT 时返回 null。 */
export function getTokenExpiresAt(token = getToken()): number | null {
  try {
    const part = token.split(".")[1];
    if (!part) return null;
    const base64 = part.replace(/-/g, "+").replace(/_/g, "/");
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), "=");
    const payload = JSON.parse(atob(padded)) as { exp?: number };
    return typeof payload.exp === "number" ? payload.exp * 1000 : null;
  } catch {
    return null;
  }
}

/** 登录令牌是否已过期；无法解析过期时间时按未过期处理，交由服务端判定。 */
export function isTokenExpired(token = getToken()): boolean {
  if (!token) return true;
  const expiresAt = getTokenExpiresAt(token);
  if (expiresAt === null) return false;
  return expiresAt <= Date.now();
}

/** 清理前端保存的 OAuth 2.1 相关临时数据（localStorage / sessionStorage）。 */
export function clearOAuthClientStorage() {
  const storageKeys: Storage[] = [];
  try {
    storageKeys.push(window.localStorage, window.sessionStorage);
  } catch {
    return;
  }
  for (const storage of storageKeys) {
    try {
      const keys: string[] = [];
      for (let index = 0; index < storage.length; index += 1) {
        const key = storage.key(index);
        if (!key) continue;
        if (/^oauth/i.test(key)
          || key.startsWith("jobtrack.oauth")
          || key.startsWith("jobtrack.sso")) {
          keys.push(key);
        }
      }
      keys.forEach((key) => storage.removeItem(key));
    } catch {
      // 忽略隐私模式等存储不可用场景。
    }
  }
}

export function clearToken() {
  try {
    localStorage.removeItem(TOKEN_KEY);
    sessionStorage.removeItem(TOKEN_KEY);
  } catch {
    // 存储不可用时忽略。
  }
  clearOAuthClientStorage();
}

export interface RequestOptions extends AxiosRequestConfig {
  handleUnauthorized?: boolean;
}

function isApiResult<T>(payload: unknown): payload is ApiResult<T> {
  return (
    !!payload &&
    typeof payload === "object" &&
    typeof (payload as ApiResult<T>).code === "number" &&
    typeof (payload as ApiResult<T>).message === "string"
  );
}

async function parseBlobPayload(blob: Blob): Promise<unknown> {
  try {
    return JSON.parse(await blob.text());
  } catch {
    return undefined;
  }
}

/**
 * 所有 controller 模块共用的请求方法。
 * 后端统一返回 { code, message, data }：成功时只把 data 交给页面，
 * 失败时按 code + message 抛出 ApiError；401 时清理 token 并广播事件。
 */
export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { handleUnauthorized = true, ...config } = options;
  try {
    const response = await http.request<ApiResult<T> | T>({ url: path, ...config });
    if (config.responseType === "blob") {
      return response.data as T;
    }
    const payload = response.data;
    if (isApiResult<T>(payload)) {
      if (payload.code === 200) {
        return payload.data as T;
      }
      throw new ApiError(payload.message || "请求失败", payload.code, String(payload.code));
    }
    return payload as T;
  } catch (error) {
    if (error instanceof ApiError) {
      throw error;
    }
    if (!axios.isAxiosError(error)) {
      throw new ApiError("网络连接失败", 0, "network_error");
    }
    const status = error.response?.status ?? 0;
    let payload = error.response?.data as ApiResult<unknown> | { error?: string } | Blob | undefined;
    if (payload instanceof Blob) {
      payload = (await parseBlobPayload(payload)) as ApiResult<unknown> | undefined;
    }
    const body = payload as (ApiResult<unknown> & { error?: string }) | undefined;
    const code = typeof body?.code === "number" ? body.code : status;
    const message = body?.message ?? body?.error ?? "请求失败";
    if (status === 401 && handleUnauthorized) {
      clearToken();
      window.dispatchEvent(new CustomEvent("jobtrack:unauthorized"));
    }
    if (status === 0) {
      throw new ApiError("网络连接失败", 0, "network_error");
    }
    throw new ApiError(message, code, body?.errorCode ?? String(code));
  }
}

export function downloadBlob(blob: Blob, fileName: string) {
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = fileName;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}
