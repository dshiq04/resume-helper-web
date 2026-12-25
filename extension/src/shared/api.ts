import { REQUEST_ID_HEADER } from "./constants";
import { http } from "./http";
import { validate as validateOAuth } from "./oauth";
import type { ApiResult, CredentialInfo, Translator } from "./types";
import { newRequestId, normalizeServer, serverYearFrom } from "./utils";

interface ApiRequestOptions {
  method?: string;
  headers?: Record<string, string>;
  body?: string;
  timeout?: number;
}

function parseEnvelope<T>(rawPayload: unknown, status: number): ApiResult<T> {
  let payload = rawPayload;
  if (typeof payload === "string") {
    try {
      payload = JSON.parse(payload);
    } catch {
      payload = null;
    }
  }
  const envelope = payload && typeof payload === "object"
    && typeof (payload as { code?: unknown }).code === "number"
    ? (payload as { code: number; message?: string | null; data?: T | null })
    : null;
  return {
    ok: status >= 200 && status < 300,
    status,
    code: envelope ? envelope.code : status,
    message: envelope ? envelope.message ?? null : null,
    data: envelope ? (envelope.data ?? null) : (payload as T | null),
  };
}

export async function apiRequest<T = unknown>(
  serverUrl: string,
  credential: string,
  path: string,
  options: ApiRequestOptions = {},
): Promise<ApiResult<T>> {
  const headers: Record<string, string> = {
    Accept: "application/json",
    ...(options.headers || {}),
  };
  if (credential) {
    headers.Authorization = `Bearer ${credential}`;
  }
  // 写请求统一携带 UUID 请求标识，后端从 X-Request-Id 读取，与唯一索引配合防重复提交。
  const method = (options.method || "GET").toUpperCase();
  const hasRequestId = Object.keys(headers)
    .some((key) => key.toLowerCase() === REQUEST_ID_HEADER.toLowerCase());
  if (["POST", "PUT", "PATCH", "DELETE"].includes(method) && !hasRequestId) {
    headers[REQUEST_ID_HEADER] = newRequestId();
  }
  const response = await http.request({
    url: `${serverUrl}/api${path}`,
    method,
    headers,
    data: options.body,
    timeout: options.timeout,
  });
  return parseEnvelope<T>(response.data, response.status);
}

export async function validateCode(
  serverUrl: string,
  code: string,
): Promise<ApiResult<CredentialInfo>> {
  const response = await http.post(
    `${serverUrl}/api/tokens/validate`,
    JSON.stringify({ code }),
    {
      headers: { "Content-Type": "application/json", [REQUEST_ID_HEADER]: newRequestId() },
    },
  );
  return parseEnvelope<CredentialInfo>(response.data, response.status);
}

export async function validateSsoCredential(
  serverUrl: string,
  token: string,
): Promise<ApiResult<CredentialInfo>> {
  const result = await validateOAuth(serverUrl, token);
  return {
    ok: result.data !== null && result.status >= 200 && result.status < 300,
    status: result.status,
    code: result.code,
    message: result.message,
    data: (result.data as CredentialInfo | null) ?? null,
  };
}

export async function validateCredential(
  serverUrl: string,
  value: string,
): Promise<ApiResult<CredentialInfo>> {
  const token = String(value || "").trim();
  if (token.startsWith("rt_")) {
    return validateCode(serverUrl, token);
  }
  return validateSsoCredential(serverUrl, token);
}

export function validateSsoKey(result: ApiResult<CredentialInfo> | null): string {
  const reason = result?.data?.reason;
  if (reason === "banned") {
    return "common.msgBanned";
  }
  if (result?.status === 410 || reason === "expired") {
    return "common.msgSsoExpired";
  }
  if (result?.status === 403 || reason === "disabled") {
    return "common.msgSsoDisabled";
  }
  if (result?.status === 429) {
    return "common.msgRateLimited";
  }
  if (result?.status === 503 || reason === "maintenance") {
    return "common.msgValidateFailed";
  }
  if (result?.status === 400) {
    return "common.msgInvalidShort";
  }
  return "common.msgSsoInvalid";
}

export function validateSsoMessage(result: ApiResult<CredentialInfo> | null, t: Translator): string {
  return t(validateSsoKey(result));
}

/** 失效/过期类校验结果：可尝试用 refresh_token 刷新后重试一次。 */
export function isRefreshableSsoResult(result: ApiResult<CredentialInfo> | null): boolean {
  if (!result) return false;
  const reason = result.data?.reason;
  return result.status === 401
    || result.status === 410
    || reason === "expired"
    || reason === "invalid";
}

/** 刷新令牌已失效并清理本地凭证后使用的统一无效结果。 */
export function invalidSsoResult(): ApiResult<CredentialInfo> {
  return {
    ok: false,
    status: 401,
    code: 401,
    message: null,
    data: { valid: false, reason: "invalid" },
  };
}

/** 临时性校验失败（断网、服务维护等）不要求重新登录，保留本地 OAuth 凭证稍后重试。 */
export function isTransientSsoResult(result: ApiResult<CredentialInfo> | null): boolean {
  if (!result) return true;
  const reason = result.data?.reason;
  return result.status === 0
    || result.status === 429
    || result.status >= 500
    || reason === "maintenance";
}

export function validateKey(result: ApiResult<CredentialInfo> | null): string {
  const reason = result?.data?.reason;
  if (reason === "banned") {
    return "common.msgBanned";
  }
  if (result?.status === 410 || reason === "expired") {
    return "common.msgExpired";
  }
  if (result?.status === 403 || reason === "disabled") {
    return "common.msgDisabled";
  }
  if (result?.status === 401 || reason === "invalid") {
    return "common.msgInvalidCode";
  }
  if (result?.status === 429) {
    return "common.msgRateLimited";
  }
  if (result?.status === 400) {
    return "common.msgInvalidShort";
  }
  return "common.msgValidateFailed";
}

export function validateMessage(result: ApiResult<CredentialInfo> | null, t: Translator): string {
  return t(validateKey(result));
}

/** 探测服务器时间，用于按服务器年度录入。 */
export async function refreshServerClock(
  serverUrl: string,
): Promise<{ year: number | null; offline: boolean }> {
  try {
    const response = await http.get(`${serverUrl}/api/health`, {
      headers: { Accept: "application/json" },
    });
    if (response.status < 200 || response.status >= 300) {
      return { year: null, offline: true };
    }
    const result = parseEnvelope<{ time?: string }>(response.data, response.status);
    const year = serverYearFrom(result.data && result.data.time);
    return { year, offline: !year };
  } catch {
    return { year: null, offline: true };
  }
}

export async function testServer(host: string, port: string): Promise<boolean> {
  try {
    const response = await http.get(`${normalizeServer(host, port)}/api/health`, {
      headers: { Accept: "application/json" },
      timeout: 5000,
    });
    return response.status >= 200 && response.status < 300;
  } catch {
    return false;
  }
}



