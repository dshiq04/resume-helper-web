import {
  CODE_KEY,
  LEGACY_SSO_TOKENS_KEY,
  PENDING_KEY,
  SERVER_KEY,
  SSO_EXPIRES_AT_KEY,
  SSO_REFRESH_TOKEN_KEY,
  SSO_TOKEN_KEY,
} from "../shared/constants";
import { http } from "../shared/http";
import { resolveExpiresAt } from "../shared/oauth";
import type { StoredOAuthPending } from "../shared/types";

chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.create({
    id: "jobtrack-add",
    title: chrome.i18n.getMessage("contextMenuTitle") || "加入投递台账",
    contexts: ["page", "link", "selection"],
  });
});

chrome.contextMenus.onClicked.addListener((info, tab) => {
  if (info.menuItemId !== "jobtrack-add") return;
  const link = info.linkUrl || info.pageUrl || "";
  const title = info.selectionText || (tab && tab.title) || "";
  const url =
    chrome.runtime.getURL("popup.html") +
    `?link=${encodeURIComponent(link)}&title=${encodeURIComponent(title)}`;
  chrome.windows.create({
    url,
    type: "popup",
    width: 400,
    height: 640,
  });
});

// ---------- OAuth 2.1 单点登录（回调换取令牌） ----------

function notifyExtensionPages(message: unknown) {
  try {
    const result = chrome.runtime.sendMessage(message) as Promise<unknown> | undefined;
    if (result && typeof result.catch === "function") {
      result.catch(() => {});
    }
  } catch {
    // 没有打开的扩展页面时忽略。
  }
}

async function exchangeToken(pending: StoredOAuthPending, code: string) {
  const form = new URLSearchParams();
  form.set("grant_type", "authorization_code");
  form.set("code", code);
  form.set("redirect_uri", pending.redirectUri);
  form.set("client_id", pending.clientId);
  form.set("code_verifier", pending.verifier);
  let response;
  try {
    response = await http.post(
      pending.serverUrl + "/oauth2/token",
      form.toString(),
      {
        headers: {
          "Content-Type": "application/x-www-form-urlencoded",
          Accept: "application/json",
        },
      },
    );
  } catch {
    throw new Error("network_error");
  }
  const payload = (response.data && typeof response.data === "object"
    ? response.data
    : null) as {
    access_token?: string;
    token_type?: string;
    expires_in?: number;
    refresh_token?: string;
    scope?: string;
    error?: string;
    error_description?: string;
  } | null;
  if (response.status < 200 || response.status >= 300 || !payload || !payload.access_token) {
    const failure = new Error(
      (payload && (payload.error_description || payload.error)) || "token_exchange_failed",
    ) as Error & { code?: string };
    failure.code = payload?.error ?? undefined;
    throw failure;
  }
  const expiresAt = resolveExpiresAt(payload.expires_in, payload.access_token);
  return {
    token: payload.access_token,
    tokenType: payload.token_type || "Bearer",
    expiresIn: payload.expires_in,
    expiresAt,
    refreshToken: payload.refresh_token,
    scope: payload.scope,
  };
}

interface ExternalCallbackPayload {
  state?: string;
  code?: string;
  error?: string;
  errorDescription?: string;
}

async function handleExternalCallback(message: ExternalCallbackPayload) {
  const stored = await chrome.storage.local.get(PENDING_KEY);
  const pending = stored[PENDING_KEY] as StoredOAuthPending | undefined;
  if (!pending) {
    return { ok: false, error: "no_pending_login" };
  }
  if (message.state !== pending.state) {
    return { ok: false, error: "state_mismatch" };
  }
  if (message.error) {
    await chrome.storage.local.remove(PENDING_KEY);
    return { ok: false, error: message.errorDescription || message.error, code: message.error };
  }
  if (!message.code) {
    await chrome.storage.local.remove(PENDING_KEY);
    return { ok: false, error: "missing_code" };
  }
  try {
    const token = await exchangeToken(pending, message.code);
    await chrome.storage.local.set({
      [SERVER_KEY]: pending.serverUrl,
      [SSO_TOKEN_KEY]: token.token,
      [SSO_REFRESH_TOKEN_KEY]: token.refreshToken || "",
      [SSO_EXPIRES_AT_KEY]: token.expiresAt > 0 ? String(token.expiresAt) : "",
      [CODE_KEY]: "",
    });
    await chrome.storage.local.remove([PENDING_KEY, LEGACY_SSO_TOKENS_KEY]);
    notifyExtensionPages({
      type: "jobtrack:oauth-result",
      requestId: pending.requestId,
      ok: true,
      token: token.token,
      tokenType: token.tokenType,
      expiresIn: token.expiresIn,
      expiresAt: token.expiresAt,
      refreshToken: token.refreshToken,
      scope: token.scope,
    });
    return { ok: true };
  } catch (error) {
    await chrome.storage.local.remove(PENDING_KEY);
    const failure = error as Error & { code?: string };
    const message = failure && failure.message ? failure.message : "token_exchange_failed";
    notifyExtensionPages({
      type: "jobtrack:oauth-result",
      requestId: pending.requestId,
      ok: false,
      error: message,
      code: failure && failure.code,
    });
    return { ok: false, error: message };
  }
}

async function removeTab(tabId: number): Promise<void> {
  return new Promise((resolve, reject) => {
    chrome.tabs.remove(tabId, () => {
      const error = chrome.runtime.lastError;
      if (error) {
        reject(new Error(error.message || "close_tab_failed"));
        return;
      }
      resolve();
    });
  });
}

async function handleExternalLogout() {
  const stored = await chrome.storage.local.get([SSO_TOKEN_KEY, SERVER_KEY]);
  const token = stored[SSO_TOKEN_KEY] as string | undefined;
  const serverUrl = String(stored[SERVER_KEY] || "").replace(/\/+$/, "");
  if (token && serverUrl) {
    try {
      await http.post(serverUrl + "/api/oauth/logout", null, {
        headers: {
          Accept: "application/json",
          Authorization: `Bearer ${token}`,
        },
      });
    } catch {
      // 网络异常时仍清理本地保存的 OAuth 令牌。
    }
  }
  // 保留空值而不是直接删除，扩展页面据此同步清理 localStorage 中的旧凭证。
  await chrome.storage.local.set({
    [SSO_TOKEN_KEY]: "",
    [SSO_REFRESH_TOKEN_KEY]: "",
    [SSO_EXPIRES_AT_KEY]: "",
  });
  await chrome.storage.local.remove([PENDING_KEY, LEGACY_SSO_TOKENS_KEY]);
  notifyExtensionPages({ type: "jobtrack:oauth-logged-out" });
  return { ok: true };
}

// 接收 React 页面 / 回调页通过 chrome.runtime.sendMessage 发来的授权码、退出、关闭页面请求。
chrome.runtime.onMessageExternal.addListener((message: Record<string, unknown> | undefined, sender, sendResponse) => {
  if (!message) {
    return undefined;
  }
  if (message.type === "resumetrail:oauth-logout") {
    handleExternalLogout()
      .then((result) => sendResponse(result))
      .catch(() => sendResponse({ ok: false }));
    return true;
  }
  if (message.type === "resumetrail:oauth-close-tab") {
    const tabId = sender && sender.tab && sender.tab.id;
    if (typeof tabId !== "number") {
      sendResponse({ ok: false, error: "missing_tab" });
      return undefined;
    }
    removeTab(tabId)
      .then(() => sendResponse({ ok: true }))
      .catch((error) => sendResponse({
        ok: false,
        error: error && error.message ? error.message : "close_tab_failed",
      }));
    return true;
  }
  if (message.type !== "resumetrail:oauth-callback") {
    return undefined;
  }
  handleExternalCallback(message as unknown as ExternalCallbackPayload)
    .then((result) => sendResponse(result))
    .catch((error) => sendResponse({
      ok: false,
      error: error && error.message ? error.message : "oauth_failed",
    }));
  return true;
});
