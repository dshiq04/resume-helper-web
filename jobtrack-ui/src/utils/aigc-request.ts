import axios, { type AxiosRequestConfig } from "axios";
import { v4 as uuidv4 } from "uuid";
import { ApiError, REQUEST_ID_HEADER, type RequestOptions } from "./request";
import {
  AIGC_TOKEN_KEY,
  clearAigcLogin,
  ensureAigcAccessToken,
  getAigcAccessToken,
} from "./aigc-oauth";
// 与 i18n.tsx 的 LANG_KEY 一致：后端按 Accept-Language 返回本地化错误提示。
const LANG_KEY = "jobtrack.lang";

/**
 * AIGC 服务默认与主后端同源部署，由 Vite / Nginx 将 /api/aigc 转发到 jobtrack-aigc。
 * 前后端不同域时可通过 VITE_AIGC_API_BASE_URL 配置完整地址。
 */
const AIGC_API_BASE = (
  import.meta.env.VITE_AIGC_API_BASE_URL || "/api/aigc"
).replace(/\/+$/, "");

/** 拼接 AIGC 接口地址（用于 EventSource 等无法走 axios 的场景）。 */
export function aigcUrl(path: string) {
  const normalized = path.startsWith("/") ? path : `/${path}`;
  return `${AIGC_API_BASE}${normalized}`;
}

const http = axios.create({
  baseURL: AIGC_API_BASE,
  timeout: 30_000,
  headers: { Accept: "application/json" },
});

http.interceptors.request.use((config) => {
  const token = getAigcToken();
  if (token) {
    config.headers.set("Authorization", `Bearer ${token}`);
  }
  const lang = localStorage.getItem(LANG_KEY);
  if (lang) {
    config.headers.set("Accept-Language", lang);
  }
  // 与 request.ts 保持一致：统一携带 UUID，供后端做幂等与频次统计。
  if (!config.headers.has(REQUEST_ID_HEADER)) {
    config.headers.set(REQUEST_ID_HEADER, uuidv4());
  }
  return config;
});

/** AIGC 统一响应结构：成功 code=200，失败为 HTTP 错误码。 */
interface AigcResult<T> {
  code: number;
  message: string;
  errorCode?: string;
  data?: T;
}

export function getAigcToken() {
  return getAigcAccessToken();
}

export function setAigcToken(token: string) {
  localStorage.setItem(AIGC_TOKEN_KEY, token);
}

export function clearAigcToken() {
  try {
    localStorage.removeItem(AIGC_TOKEN_KEY);
  } catch {
    // 存储不可用时忽略。
  }
}

function isAigcResult<T>(payload: unknown): payload is AigcResult<T> {
  return (
    !!payload &&
    typeof payload === "object" &&
    typeof (payload as AigcResult<T>).code === "number" &&
    typeof (payload as AigcResult<T>).message === "string"
  );
}

async function parseBlobPayload(blob: Blob): Promise<unknown> {
  try {
    return JSON.parse(await blob.text());
  } catch {
    return undefined;
  }
}

function requestStatus(error: unknown): number {
  if (error instanceof ApiError) return error.status;
  if (axios.isAxiosError(error)) return error.response?.status ?? 0;
  return 0;
}

async function executeAigcRequest<T>(config: AxiosRequestConfig): Promise<T> {
  const response = await http.request<AigcResult<T> | T>(config);
  if (config.responseType === "blob") {
    return response.data as T;
  }
  const payload = response.data;
  if (isAigcResult<T>(payload)) {
    if (payload.code === 200) {
      return payload.data as T;
    }
    throw new ApiError(
      payload.message || "请求失败",
      payload.code,
      String(payload.code),
    );
  }
  return payload as T;
}

async function normalizeAigcError(
  error: unknown,
  handleUnauthorized: boolean,
): Promise<ApiError> {
  if (error instanceof ApiError) {
    if (handleUnauthorized && error.status === 401) {
      clearAigcLogin();
      window.dispatchEvent(new CustomEvent("jobtrack:aigc:unauthorized"));
    }
    return error;
  }
  if (!axios.isAxiosError(error)) {
    return new ApiError("网络连接失败", 0, "network_error");
  }
  const status = error.response?.status ?? 0;
  let payload = error.response?.data as
    | AigcResult<unknown>
    | { error?: string }
    | Blob
    | undefined;
  if (payload instanceof Blob) {
    payload = (await parseBlobPayload(payload)) as AigcResult<unknown> | undefined;
  }
  const body = payload as (AigcResult<unknown> & { error?: string }) | undefined;
  const code = typeof body?.code === "number" ? body.code : status;
  const message = body?.message ?? body?.error ?? "请求失败";
  if (status === 401 && handleUnauthorized) {
    clearAigcLogin();
    window.dispatchEvent(new CustomEvent("jobtrack:aigc:unauthorized"));
  }
  if (status === 0) {
    return new ApiError("网络连接失败", 0, "network_error");
  }
  return new ApiError(message, code, body?.errorCode ?? String(code));
}

/**
 * AIGC 模块请求方法。
 * 响应结构与主后端一致（{ code, message, data }）：成功时返回 data，
 * 失败时抛出 ApiError。access_token 即将过期或返回 401 时会自动用 refresh_token
 * 刷新并重试一次；刷新失败才清理登录态并广播 unauthorized 事件。
 */
export async function aigcRequest<T>(
  path: string,
  options: RequestOptions = {},
): Promise<T> {
  const { handleUnauthorized = true, ...config } = options;
  let usedToken = getAigcToken();
  if (handleUnauthorized) {
    try {
      await ensureAigcAccessToken();
    } catch {
      // 提前刷新失败时继续尝试当前令牌，后续 401 会再走强制刷新。
    }
    usedToken = getAigcToken();
  }
  const requestConfig: AxiosRequestConfig = { url: path, ...config };
  try {
    return await executeAigcRequest<T>(requestConfig);
  } catch (error) {
    if (handleUnauthorized && requestStatus(error) === 401) {
      let nextToken = getAigcToken();
      try {
        nextToken = await ensureAigcAccessToken({ force: true, failedToken: usedToken });
      } catch (refreshError) {
        throw await normalizeAigcError(refreshError, false);
      }
      if (nextToken && nextToken !== usedToken) {
        try {
          return await executeAigcRequest<T>(requestConfig);
        } catch (retryError) {
          throw await normalizeAigcError(retryError, handleUnauthorized);
        }
      }
    }
    throw await normalizeAigcError(error, handleUnauthorized);
  }
}
