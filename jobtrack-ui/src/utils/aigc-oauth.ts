import { apiUrl, oauthUrl } from "./request";
import { sha256 } from "./sha256";

export const AIGC_TOKEN_KEY = "jobtrack.aigc.token";
export const AIGC_REFRESH_TOKEN_KEY = "jobtrack.aigc.refreshToken";
export const AIGC_EXPIRES_AT_KEY = "jobtrack.aigc.expiresAt";
const PENDING_KEY = "jobtrack.oauthPending";
const CLIENT_ID = (import.meta.env.VITE_OAUTH_CLIENT_ID || "resumetrail-aigc").trim();
const SCOPE = "dashboard applications resumes job_fairs shares statistics trash";
const PENDING_TTL_MS = 10 * 60 * 1000;
const REFRESH_SKEW_MS = 30_000;

export class AigcOAuthRefreshError extends Error {
  code?: string;
  rejected: boolean;

  constructor(message: string, code: string | undefined, rejected: boolean) {
    super(message);
    this.name = "AigcOAuthRefreshError";
    this.code = code;
    this.rejected = rejected;
  }
}

interface AigcOAuthPending {
  verifier: string;
  state: string;
  redirectUri: string;
  returnTo: string;
  createdAt: number;
}

export interface AigcTokenResult {
  token: string;
  tokenType: string;
  expiresIn?: number;
  expiresAt?: number;
  refreshToken?: string;
  scope?: string;
  returnTo: string;
}

function base64Url(bytes: ArrayBuffer | Uint8Array): string {
  const list = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  let binary = "";
  for (const byte of list) {
    binary += String.fromCharCode(byte);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function randomString(length = 64): string {
  const bytes = new Uint8Array(length);
  crypto.getRandomValues(bytes);
  return base64Url(bytes).replace(/[^A-Za-z0-9\-._~]/g, "").slice(0, length);
}

async function pkceChallenge(verifier: string): Promise<string> {
  const data = new TextEncoder().encode(verifier);
  // 局域网 HTTP 访问时不是安全上下文，crypto.subtle 不可用，退回纯 JS SHA-256。
  const subtle = globalThis.crypto?.subtle;
  if (subtle && typeof subtle.digest === "function") {
    try {
      return base64Url(await subtle.digest("SHA-256", data));
    } catch {
      // 某些浏览器在非安全上下文暴露 subtle 但调用报错，继续使用兜底实现。
    }
  }
  return base64Url(sha256(data));
}

function readPendingOAuthLogin(): AigcOAuthPending | null {
  try {
    const raw = localStorage.getItem(PENDING_KEY);
    if (!raw) return null;
    const pending = JSON.parse(raw) as Partial<AigcOAuthPending>;
    if (!pending.state || !pending.verifier || !pending.redirectUri
        || typeof pending.createdAt !== "number"
        || !Number.isFinite(pending.createdAt)) {
      localStorage.removeItem(PENDING_KEY);
      return null;
    }
    if (Date.now() - pending.createdAt > PENDING_TTL_MS) {
      localStorage.removeItem(PENDING_KEY);
      return null;
    }
    return pending as AigcOAuthPending;
  } catch {
    return null;
  }
}

/** 读取当前未过期的网页端 OAuth 登录 pending state，用于区分扩展回调与网页回调。 */
export function getPendingOAuthState(): string | null {
  return readPendingOAuthLogin()?.state ?? null;
}

export function hasPendingOAuthLogin(): boolean {
  return readPendingOAuthLogin() !== null;
}

export function clearPendingOAuthLogin(): void {
  try {
    localStorage.removeItem(PENDING_KEY);
  } catch {
    // 忽略存储不可用。
  }
}

export function getAigcAccessToken(): string {
  try {
    return localStorage.getItem(AIGC_TOKEN_KEY) ?? "";
  } catch {
    return "";
  }
}

export function getAigcRefreshToken(): string {
  try {
    return localStorage.getItem(AIGC_REFRESH_TOKEN_KEY) ?? "";
  } catch {
    return "";
  }
}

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

function computeExpiresAt(expiresIn: number | undefined, token: string): number {
  if (typeof expiresIn === "number" && expiresIn > 0) {
    return Date.now() + expiresIn * 1000;
  }
  return parseJwtExpiry(token) ?? 0;
}

export function getAigcExpiresAt(): number {
  try {
    const raw = localStorage.getItem(AIGC_EXPIRES_AT_KEY);
    const parsed = raw ? Number(raw) : 0;
    if (Number.isFinite(parsed) && parsed > 0) return parsed;
  } catch {
    // 忽略存储不可用。
  }
  const token = getAigcAccessToken();
  return token ? (parseJwtExpiry(token) ?? 0) : 0;
}

export function isAigcTokenExpiring(skewMs = REFRESH_SKEW_MS): boolean {
  const token = getAigcAccessToken();
  if (!token) return true;
  const expiresAt = getAigcExpiresAt();
  if (!expiresAt) return false;
  return expiresAt - Date.now() <= skewMs;
}

export function clearAigcLogin(): void {
  try {
    localStorage.removeItem(AIGC_TOKEN_KEY);
    localStorage.removeItem(AIGC_REFRESH_TOKEN_KEY);
    localStorage.removeItem(AIGC_EXPIRES_AT_KEY);
    localStorage.removeItem(PENDING_KEY);
  } catch {
    // 忽略存储不可用。
  }
}

/** 发起 OAuth 2.1 Authorization Code + PKCE 登录，授权完成后由 /oauth/callback 换取令牌。 */
export async function startAigcOAuthLogin(returnTo = "/ai"): Promise<void> {
  // 先同步打开新标签页，避免等待 PKCE 计算后被浏览器当作弹窗拦截。
  const authWindow = window.open("about:blank", "_blank");
  try {
    const verifier = randomString(64);
    const state = randomString(32);
    const redirectUri = `${window.location.origin}/oauth/callback`;
    const pending: AigcOAuthPending = {
      verifier,
      state,
      redirectUri,
      returnTo,
      createdAt: Date.now(),
    };

    const url = new URL(oauthUrl("/oauth2/authorize"), window.location.origin);
    url.searchParams.set("response_type", "code");
    url.searchParams.set("client_id", CLIENT_ID);
    url.searchParams.set("redirect_uri", redirectUri);
    url.searchParams.set("scope", SCOPE);
    url.searchParams.set("state", state);
    url.searchParams.set("code_challenge", await pkceChallenge(verifier));
    url.searchParams.set("code_challenge_method", "S256");
    // PKCE 计算成功后再写入 pending，避免失败后留下脏数据干扰扩展回调。
    localStorage.setItem(PENDING_KEY, JSON.stringify(pending));
    const authUrl = url.toString();
    if (authWindow) {
      authWindow.location.href = authUrl;
    } else {
      // 浏览器拦截弹窗时降级为当前页跳转。
      window.location.href = authUrl;
    }
  } catch (error) {
    try {
      localStorage.removeItem(PENDING_KEY);
    } catch {
      // 忽略存储不可用。
    }
    authWindow?.close();
    throw error;
  }
}

/** 在 /oauth/callback 用授权码 + PKCE verifier 换取 access_token/refresh_token。 */
export async function completeAigcOAuthLogin(code: string, state: string): Promise<AigcTokenResult> {
  let pending: AigcOAuthPending | null = null;
  try {
    const raw = localStorage.getItem(PENDING_KEY);
    pending = raw ? (JSON.parse(raw) as AigcOAuthPending) : null;
  } catch {
    pending = null;
  }
  if (!pending) {
    throw new Error("oauth_session_expired");
  }
  if (Date.now() - pending.createdAt > PENDING_TTL_MS) {
    localStorage.removeItem(PENDING_KEY);
    throw new Error("oauth_session_expired");
  }
  if (pending.state !== state) {
    throw new Error("oauth_state_mismatch");
  }

  const form = new URLSearchParams();
  form.set("grant_type", "authorization_code");
  form.set("code", code);
  form.set("redirect_uri", pending.redirectUri);
  form.set("client_id", CLIENT_ID);
  form.set("code_verifier", pending.verifier);

  const response = await fetch(new URL(oauthUrl("/oauth2/token"), window.location.origin).toString(), {
    method: "POST",
    headers: {
      "Content-Type": "application/x-www-form-urlencoded",
      Accept: "application/json",
    },
    body: form.toString(),
  });
  const payload = (await response.json().catch(() => null)) as {
    access_token?: string;
    token_type?: string;
    expires_in?: number;
    refresh_token?: string;
    scope?: string;
    error?: string;
    error_description?: string;
  } | null;
  if (!response.ok || !payload?.access_token) {
    throw new Error(payload?.error_description || payload?.error || "token_exchange_failed");
  }
  localStorage.setItem(AIGC_TOKEN_KEY, payload.access_token);
  const expiresAt = computeExpiresAt(payload.expires_in, payload.access_token);
  if (expiresAt > 0) {
    localStorage.setItem(AIGC_EXPIRES_AT_KEY, String(expiresAt));
  } else {
    localStorage.removeItem(AIGC_EXPIRES_AT_KEY);
  }
  if (payload.refresh_token) {
    localStorage.setItem(AIGC_REFRESH_TOKEN_KEY, payload.refresh_token);
  } else {
    localStorage.removeItem(AIGC_REFRESH_TOKEN_KEY);
  }
  localStorage.removeItem(PENDING_KEY);
  return {
    token: payload.access_token,
    tokenType: payload.token_type || "Bearer",
    expiresIn: payload.expires_in,
    expiresAt: expiresAt > 0 ? expiresAt : undefined,
    refreshToken: payload.refresh_token,
    scope: payload.scope,
    returnTo: pending.returnTo || "/ai",
  };
}

let refreshPromise: Promise<AigcTokenResult> | null = null;

async function doRefreshAigcToken(refreshToken: string): Promise<AigcTokenResult> {
  const form = new URLSearchParams();
  form.set("grant_type", "refresh_token");
  form.set("refresh_token", refreshToken);
  form.set("client_id", CLIENT_ID);
  const response = await fetch(new URL(oauthUrl("/oauth2/token"), window.location.origin).toString(), {
    method: "POST",
    headers: {
      "Content-Type": "application/x-www-form-urlencoded",
      Accept: "application/json",
    },
    body: form.toString(),
  });
  const payload = (await response.json().catch(() => null)) as {
    access_token?: string;
    token_type?: string;
    expires_in?: number;
    refresh_token?: string;
    scope?: string;
    error?: string;
    error_description?: string;
  } | null;
  if (!response.ok || !payload?.access_token) {
    const code = payload?.error || "refresh_token_failed";
    const rejected = ["invalid_grant", "invalid_token", "invalid_client", "unauthorized_client"].includes(code)
      || response.status === 400
      || response.status === 401;
    throw new AigcOAuthRefreshError(
      payload?.error_description || code,
      code,
      rejected,
    );
  }
  const nextRefreshToken = payload.refresh_token || refreshToken;
  const expiresAt = computeExpiresAt(payload.expires_in, payload.access_token);
  localStorage.setItem(AIGC_TOKEN_KEY, payload.access_token);
  localStorage.setItem(AIGC_REFRESH_TOKEN_KEY, nextRefreshToken);
  if (expiresAt > 0) {
    localStorage.setItem(AIGC_EXPIRES_AT_KEY, String(expiresAt));
  } else {
    localStorage.removeItem(AIGC_EXPIRES_AT_KEY);
  }
  return {
    token: payload.access_token,
    tokenType: payload.token_type || "Bearer",
    expiresIn: payload.expires_in,
    expiresAt: expiresAt > 0 ? expiresAt : undefined,
    refreshToken: nextRefreshToken,
    scope: payload.scope,
    returnTo: "/ai",
  };
}

/** 用 refresh_token 换取新的访问令牌；轮换模式下会保存新的 refresh_token。 */
export async function refreshAigcOAuthToken(): Promise<AigcTokenResult | null> {
  const refreshToken = getAigcRefreshToken();
  if (!refreshToken) return null;
  if (!refreshPromise) {
    const accessBefore = getAigcAccessToken();
    refreshPromise = doRefreshAigcToken(refreshToken)
      .catch((error) => {
        // 其他标签页可能已完成轮换并写入新令牌，此时直接复用最新凭证。
        const latestToken = getAigcAccessToken();
        const latestRefreshToken = getAigcRefreshToken();
        if (latestToken && (latestToken !== accessBefore || latestRefreshToken !== refreshToken)) {
          return {
            token: latestToken,
            tokenType: "Bearer",
            refreshToken: latestRefreshToken,
            returnTo: "/ai",
          } as AigcTokenResult;
        }
        throw error;
      })
      .finally(() => {
        refreshPromise = null;
      });
  }
  return refreshPromise;
}

/**
 * 获取可用的 access_token：过期前主动刷新；也可在 401 后传入 failedToken 强制刷新。
 * 多个请求并发时共用同一个刷新 Promise，避免轮换模式下重复消费 refresh_token。
 */
export async function ensureAigcAccessToken(options: {
  force?: boolean;
  failedToken?: string;
} = {}): Promise<string> {
  const current = getAigcAccessToken();
  if (options.failedToken && current && current !== options.failedToken) {
    return current;
  }
  if (!options.force && current && !isAigcTokenExpiring()) {
    return current;
  }
  if (!getAigcRefreshToken()) {
    return current;
  }
  try {
    const result = await refreshAigcOAuthToken();
    return result?.token ?? getAigcAccessToken();
  } catch (error) {
    if (error instanceof AigcOAuthRefreshError && error.rejected) {
      clearAigcLogin();
      return "";
    }
    throw error;
  }
}

/**
 * 退出织梦机 OAuth 登录：携带当前 access_token 调用后端 /api/oauth/logout，
 * 删除 Redis 中的 OAuth 会话与登录会话并作废授权记录，随后清理本地令牌。
 */
export async function logoutAigcOAuthSession(): Promise<void> {
  try {
    let token = getAigcAccessToken();
    try {
      token = await ensureAigcAccessToken();
    } catch {
      // 刷新失败时仍使用当前令牌尝试注销。
    }
    if (token) {
      await fetch(new URL(apiUrl("/oauth/logout"), window.location.origin).toString(), {
        method: "POST",
        headers: {
          Accept: "application/json",
          Authorization: `Bearer ${token}`,
        },
      });
    }
  } catch {
    // 网络异常时仍清理本地令牌，服务端会话会在过期后自动失效。
  } finally {
    clearAigcLogin();
  }
}
