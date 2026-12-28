import {
  CALLBACK_PATH,
  CLIENT_ID,
  LEGACY_SSO_TOKENS_KEY,
  PENDING_KEY,
  SCOPE,
  SERVER_KEY,
  SSO_EXPIRES_AT_KEY,
  SSO_REFRESH_TOKEN_KEY,
  SSO_TOKEN_KEY,
  VALIDATE_PATH,
} from "./constants";
import { http } from "./http";
import type {
  OAuthCredential,
  OAuthResultMessage,
  OAuthTokenResult,
  StoredOAuthPending,
} from "./types";

function normalizeServer(serverUrl: string): string {
  return String(serverUrl || "").replace(/\/+$/, "");
}

const REFRESH_SKEW_MS = 30_000;
let refreshPromise: Promise<OAuthTokenResult> | null = null;

function parseJwtExpiry(token: string): number | null {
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

/** 计算 access_token 过期时间：优先使用 expires_in，其次解析 JWT exp。 */
export function resolveExpiresAt(expiresIn: number | undefined, token: string): number {
  if (typeof expiresIn === "number" && expiresIn > 0) {
    return Date.now() + expiresIn * 1000;
  }
  return parseJwtExpiry(token) ?? 0;
}

function parseStoredExpiresAt(raw: unknown): number {
  const value = typeof raw === "number" ? raw : Number(raw || 0);
  return Number.isFinite(value) && value > 0 ? value : 0;
}

function readLocalItem(key: string): string | null {
  try {
    if (typeof window === "undefined") return null;
    return window.localStorage.getItem(key);
  } catch {
    return null;
  }
}

function writeLocalItem(key: string, value: string | null): void {
  try {
    if (typeof window === "undefined") return;
    if (value === null) {
      window.localStorage.removeItem(key);
    } else {
      window.localStorage.setItem(key, value);
    }
  } catch {
    // 忽略 localStorage 不可用的情况。
  }
}

/** 清理旧版多凭证数组键（jobtrack.ssoTokens）。 */
export async function clearLegacyTokensKey(): Promise<void> {
  writeLocalItem(LEGACY_SSO_TOKENS_KEY, null);
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    try {
      await chrome.storage.local.remove(LEGACY_SSO_TOKENS_KEY);
    } catch {
      // 忽略存储异常。
    }
  }
}

/**
 * 保存 OAuth 2.1 登录凭证到单个 jobtrack.ssoToken，并写入扩展存储与 localStorage。
 * 即使后续校验失败也先保留凭证，下次打开时可直接重试校验，无需重新走登录授权。
 */
export async function saveCredential(
  token: string,
  serverUrl?: string,
  refreshToken?: string | null,
  expiresAt?: number | null,
): Promise<void> {
  const value = token || "";
  writeLocalItem(SSO_TOKEN_KEY, value || null);
  const refreshValue = refreshToken === undefined ? undefined : (refreshToken || "");
  if (refreshValue !== undefined) {
    writeLocalItem(SSO_REFRESH_TOKEN_KEY, refreshValue || null);
  }
  const expiresValue = expiresAt === undefined
    ? undefined
    : (expiresAt && expiresAt > 0 ? String(expiresAt) : "");
  if (expiresValue !== undefined) {
    writeLocalItem(SSO_EXPIRES_AT_KEY, expiresValue || null);
  }
  try {
    if (typeof chrome !== "undefined" && chrome.storage?.local) {
      const payload: Record<string, string> = { [SSO_TOKEN_KEY]: value };
      if (serverUrl) {
        payload[SERVER_KEY] = normalizeServer(serverUrl);
      }
      if (refreshValue !== undefined) {
        payload[SSO_REFRESH_TOKEN_KEY] = refreshValue;
      }
      if (expiresValue !== undefined) {
        payload[SSO_EXPIRES_AT_KEY] = expiresValue;
      }
      await chrome.storage.local.set(payload);
      await chrome.storage.local.remove(LEGACY_SSO_TOKENS_KEY);
    }
  } catch {
    // 扩展存储不可用时仍保留 localStorage 中的凭证。
  }
}

/** 读取登录凭证：优先 chrome.storage.local，失败或缺失时回退 localStorage。 */
export async function readCredential(): Promise<OAuthCredential> {
  let storedToken = "";
  let storedServer = "";
  let storedRefreshToken = "";
  let storedExpiresAt = 0;
  let hasStoredKey = false;
  let legacyTokens: unknown = undefined;
  try {
    if (typeof chrome !== "undefined" && chrome.storage?.local) {
      const stored = await chrome.storage.local.get([
        SSO_TOKEN_KEY,
        SERVER_KEY,
        SSO_REFRESH_TOKEN_KEY,
        SSO_EXPIRES_AT_KEY,
        LEGACY_SSO_TOKENS_KEY,
      ]);
      hasStoredKey = Object.prototype.hasOwnProperty.call(stored, SSO_TOKEN_KEY);
      storedToken = (stored[SSO_TOKEN_KEY] as string) || "";
      storedServer = (stored[SERVER_KEY] as string) || "";
      storedRefreshToken = (stored[SSO_REFRESH_TOKEN_KEY] as string) || "";
      storedExpiresAt = parseStoredExpiresAt(stored[SSO_EXPIRES_AT_KEY]);
      legacyTokens = stored[LEGACY_SSO_TOKENS_KEY];
    }
  } catch {
    // 扩展存储读取失败时回退 localStorage。
  }
  // 兼容旧版数组存储：仅保留当前 ssoToken（没有时取数组第一条），随后清理数组键。
  if (!storedToken && Array.isArray(legacyTokens)) {
    for (const item of legacyTokens) {
      if (item && typeof item === "object") {
        const record = item as Record<string, unknown>;
        const token = typeof record.token === "string" ? record.token.trim() : "";
        if (token) {
          storedToken = token;
          if (!storedServer && typeof record.serverUrl === "string") {
            storedServer = normalizeServer(record.serverUrl);
          }
          break;
        }
      }
    }
    if (storedToken) {
      hasStoredKey = true;
      try {
        if (typeof chrome !== "undefined" && chrome.storage?.local) {
          await chrome.storage.local.set({
            [SSO_TOKEN_KEY]: storedToken,
            ...(storedServer ? { [SERVER_KEY]: storedServer } : {}),
          });
        }
      } catch {
        // 忽略存储异常。
      }
    }
  }
  if (legacyTokens !== undefined) {
    await clearLegacyTokensKey();
  }
  if (storedToken) {
    if (storedToken !== readLocalItem(SSO_TOKEN_KEY)) {
      writeLocalItem(SSO_TOKEN_KEY, storedToken);
    }
    if (storedRefreshToken && storedRefreshToken !== readLocalItem(SSO_REFRESH_TOKEN_KEY)) {
      writeLocalItem(SSO_REFRESH_TOKEN_KEY, storedRefreshToken);
    }
    if (storedExpiresAt > 0 && String(storedExpiresAt) !== readLocalItem(SSO_EXPIRES_AT_KEY)) {
      writeLocalItem(SSO_EXPIRES_AT_KEY, String(storedExpiresAt));
    }
    return {
      token: storedToken,
      serverUrl: storedServer,
      refreshToken: storedRefreshToken,
      expiresAt: storedExpiresAt || parseJwtExpiry(storedToken) || 0,
    };
  }
  if (hasStoredKey) {
    // chrome.storage.local 已明确清空（退出登录），同步清理 localStorage。
    writeLocalItem(SSO_TOKEN_KEY, null);
    writeLocalItem(SSO_REFRESH_TOKEN_KEY, null);
    writeLocalItem(SSO_EXPIRES_AT_KEY, null);
    return { token: "", serverUrl: storedServer, refreshToken: "", expiresAt: 0 };
  }
  const localToken = readLocalItem(SSO_TOKEN_KEY) || "";
  const localExpiresAt = parseStoredExpiresAt(readLocalItem(SSO_EXPIRES_AT_KEY));
  return {
    token: localToken,
    serverUrl: storedServer,
    refreshToken: storedRefreshToken || readLocalItem(SSO_REFRESH_TOKEN_KEY) || "",
    expiresAt: localExpiresAt
      || storedExpiresAt
      || (localToken ? parseJwtExpiry(localToken) || 0 : 0),
  };
}

export async function clearCredential(): Promise<void> {
  writeLocalItem(SSO_TOKEN_KEY, null);
  writeLocalItem(SSO_REFRESH_TOKEN_KEY, null);
  writeLocalItem(SSO_EXPIRES_AT_KEY, null);
  try {
    if (typeof chrome !== "undefined" && chrome.storage?.local) {
      await chrome.storage.local.set({
        [SSO_TOKEN_KEY]: "",
        [SSO_REFRESH_TOKEN_KEY]: "",
        [SSO_EXPIRES_AT_KEY]: "",
      });
      await chrome.storage.local.remove(LEGACY_SSO_TOKENS_KEY);
    }
  } catch {
    // 忽略存储异常。
  }
}

function base64Url(bytes: ArrayBuffer | Uint8Array): string {
  let binary = "";
  const list = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  for (const byte of list) {
    binary += String.fromCharCode(byte);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function randomString(length = 64): string {
  const bytes = new Uint8Array(length);
  crypto.getRandomValues(bytes);
  let value = base64Url(bytes);
  while (value.length < length) {
    const extra = new Uint8Array(length);
    crypto.getRandomValues(extra);
    value += base64Url(extra).replace(/[^A-Za-z0-9\-._~]/g, "");
  }
  return value.slice(0, length);
}

async function pkceChallenge(verifier: string): Promise<string> {
  const data = new TextEncoder().encode(verifier);
  const digest = await crypto.subtle.digest("SHA-256", data);
  return base64Url(digest);
}

/**
 * OAuth 2.1 Authorization Code + PKCE 单点登录：
 * 在当前扩展页面中直接记录待处理授权并打开主浏览器的普通标签页，
 * 用户完成登录 / 2FA / 授权确认后，React 回调页通知扩展后台用授权码换取 JWT。
 */
export async function login(serverUrl: string): Promise<OAuthTokenResult> {
  const base = normalizeServer(serverUrl);
  if (!base) {
    throw new Error("server_required");
  }
  const verifier = randomString(64);
  const state = randomString(32);
  const requestId = randomString(24);
  const redirectUri = base + CALLBACK_PATH;
  const authorizeUrl = new URL(base + "/oauth2/authorize");
  authorizeUrl.searchParams.set("response_type", "code");
  authorizeUrl.searchParams.set("client_id", CLIENT_ID);
  authorizeUrl.searchParams.set("redirect_uri", redirectUri);
  authorizeUrl.searchParams.set("scope", SCOPE);
  authorizeUrl.searchParams.set("state", state);
  authorizeUrl.searchParams.set("code_challenge", await pkceChallenge(verifier));
  authorizeUrl.searchParams.set("code_challenge_method", "S256");

  const pending: StoredOAuthPending = {
    requestId,
    state,
    verifier,
    redirectUri,
    serverUrl: base,
    clientId: CLIENT_ID,
    createdAt: Date.now(),
  };

  return new Promise<OAuthTokenResult>((resolve, reject) => {
    let settled = false;
    const cleanup = () => {
      chrome.runtime.onMessage.removeListener(onMessage);
    };
    const finish = (callback: (value: OAuthTokenResult) => void, value: OAuthTokenResult) => {
      if (settled) return;
      settled = true;
      cleanup();
      callback(value);
    };
    const fail = (error: unknown) => {
      if (settled) return;
      settled = true;
      cleanup();
      reject(error);
    };
    const onMessage = (message: OAuthResultMessage) => {
      if (!message || message.type !== "jobtrack:oauth-result"
          || message.requestId !== requestId) {
        return;
      }
      if (message.ok && message.token) {
        // 拿到令牌后立即持久化，即使后续校验失败也保留凭证供下次重试。
        void saveCredential(
          message.token,
          base,
          message.refreshToken,
          message.expiresAt,
        ).then(() => {
          finish(resolve, {
            token: message.token as string,
            tokenType: message.tokenType || "Bearer",
            expiresIn: message.expiresIn,
            expiresAt: message.expiresAt,
            scope: message.scope || SCOPE,
            refreshToken: message.refreshToken,
          });
        });
        return;
      }
      const failure = new Error(message.error || "oauth_failed") as Error & { code?: string };
      failure.code = message.code;
      fail(failure);
    };
    chrome.runtime.onMessage.addListener(onMessage as (message: unknown, sender: chrome.runtime.MessageSender, sendResponse: (response?: unknown) => void) => void);
    void (async () => {
      try {
        await chrome.storage.local.set({ [PENDING_KEY]: pending });
        await chrome.tabs.create({ url: authorizeUrl.toString(), active: true });
      } catch (error) {
        fail(error);
      }
    })();
  });
}

/** 使用 refresh_token 换取新的访问令牌；轮换模式下同时返回新的 refresh_token。 */
export async function refresh(
  serverUrl: string,
  refreshToken: string,
): Promise<OAuthTokenResult> {
  const base = normalizeServer(serverUrl);
  if (!base || !refreshToken) {
    throw new Error("refresh_token_required");
  }
  const form = new URLSearchParams();
  form.set("grant_type", "refresh_token");
  form.set("refresh_token", refreshToken);
  form.set("client_id", CLIENT_ID);
  const response = await http.post(base + "/oauth2/token", form.toString(), {
    headers: {
      "Content-Type": "application/x-www-form-urlencoded",
      Accept: "application/json",
    },
  });
  const payload = (response.data && typeof response.data === "object"
    ? response.data
    : null) as {
    access_token?: string;
    token_type?: string;
    expires_in?: number;
    scope?: string;
    refresh_token?: string;
    error?: string;
    error_description?: string;
  } | null;
  if (response.status < 200 || response.status >= 300 || !payload || !payload.access_token) {
    const failure = new Error(
      (payload && (payload.error_description || payload.error)) || "refresh_token_failed",
    ) as Error & { code?: string };
    failure.code = payload?.error ?? undefined;
    throw failure;
  }
  const nextRefreshToken = payload.refresh_token || refreshToken;
  const token = payload.access_token;
  const expiresAt = resolveExpiresAt(payload.expires_in, token);
  await saveCredential(token, base, nextRefreshToken, expiresAt);
  return {
    token,
    tokenType: payload.token_type || "Bearer",
    expiresIn: payload.expires_in,
    expiresAt: expiresAt > 0 ? expiresAt : undefined,
    scope: payload.scope,
    refreshToken: nextRefreshToken,
  };
}

function isInvalidRefreshFailure(error: unknown): boolean {
  if (!error || typeof error !== "object") return false;
  const record = error as { code?: string; message?: string };
  const code = String(record.code || "").toLowerCase();
  const message = String(record.message || "").toLowerCase();
  return ["invalid_grant", "invalid_token", "invalid_client", "unauthorized_client"].includes(code)
    || message.includes("invalid_grant")
    || message.includes("invalid_token");
}

/**
 * 获取可用凭证：access_token 即将过期时自动刷新；传入 force = true 时强制刷新。
 * 并发调用共用同一个刷新 Promise，避免 refresh_token 轮换时重复消费。
 */
export async function ensureFreshCredential(options: {
  force?: boolean;
  token?: string;
} = {}): Promise<OAuthCredential> {
  const credential = await readCredential();
  if (!credential.token || credential.token.startsWith("rt_")) {
    return credential;
  }
  if (options.token && credential.token !== options.token) {
    return credential;
  }
  const expiresAt = credential.expiresAt || parseJwtExpiry(credential.token) || 0;
  const expiring = expiresAt > 0 && expiresAt - Date.now() <= REFRESH_SKEW_MS;
  if (!options.force && !expiring) {
    return credential;
  }
  const serverUrl = normalizeServer(credential.serverUrl || "");
  if (!credential.refreshToken || !serverUrl) {
    return credential;
  }
  try {
    if (!refreshPromise) {
      refreshPromise = refresh(serverUrl, credential.refreshToken).finally(() => {
        refreshPromise = null;
      });
    }
    await refreshPromise;
    return readCredential();
  } catch (error) {
    if (isInvalidRefreshFailure(error)) {
      // 其他扩展页面可能已完成轮换并写入新令牌，此时保留最新凭证。
      const latest = await readCredential();
      if (latest.token && latest.token !== credential.token) {
        return latest;
      }
      await clearCredential();
      return { token: "", serverUrl: credential.serverUrl, refreshToken: "", expiresAt: 0 };
    }
    throw error;
  }
}

/** 退出单点登录：携带 OAuth 访问令牌请求后端删除 OAuth 会话与登录会话，令牌立即失效。 */
export async function logout(
  serverUrl: string,
  token: string,
): Promise<{ ok: boolean; status: number; message?: string | null; data?: unknown }> {
  const base = normalizeServer(serverUrl);
  try {
    const response = await http.post(base + "/api/oauth/logout", null, {
      headers: {
        Accept: "application/json",
        Authorization: `Bearer ${token}`,
      },
    });
    const payload = (response.data && typeof response.data === "object"
      ? response.data
      : null) as { code?: number; message?: string; data?: unknown } | null;
    const envelope = payload && typeof payload.code === "number" ? payload : null;
    return {
      ok: response.status >= 200 && response.status < 300,
      status: response.status,
      message: envelope ? envelope.message ?? null : null,
      data: envelope ? (envelope.data ?? null) : payload,
    };
  } catch (error) {
    return {
      ok: false,
      status: 0,
      message: error && error instanceof Error ? error.message : "network_error",
    };
  }
}

/** 调用后端校验单点登录令牌，后端会同时校验 Redis 中的 OAuth 会话与登录会话。 */
export async function validate(serverUrl: string, token: string): Promise<{
  status: number;
  code: number;
  message: string | null;
  data: unknown | null;
}> {
  const base = normalizeServer(serverUrl);
  let response;
  try {
    response = await http.post(
      base + VALIDATE_PATH,
      JSON.stringify({ token }),
      { headers: { "Content-Type": "application/json", Accept: "application/json" } },
    );
  } catch (error) {
    (error as Error & { network?: boolean }).network = true;
    throw error;
  }
  const payload = (response.data && typeof response.data === "object"
    ? response.data
    : null) as { code?: number; message?: string; data?: unknown } | null;
  const envelope = payload && typeof payload.code === "number" ? payload : null;
  return {
    status: response.status,
    code: envelope ? envelope.code as number : response.status,
    message: envelope ? envelope.message ?? null : null,
    data: envelope ? (envelope.data ?? null) : payload,
  };
}

export const JobTrackOAuth = {
  CLIENT_ID,
  SCOPE,
  SSO_TOKEN_KEY,
  SSO_REFRESH_TOKEN_KEY,
  login,
  refresh,
  ensureFreshCredential,
  logout,
  validate,
  saveCredential,
  readCredential,
  clearCredential,
  clearLegacyTokensKey,
};
