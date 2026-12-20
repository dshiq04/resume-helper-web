const DEFAULT_SERVER = "http://127.0.0.1:18080";
const SSO_TOKEN_KEY = "jobtrack.ssoToken";
const CODE_KEY = "jobtrack.accessCode";
const SERVER_KEY = "jobtrack.serverUrl";
const PENDING_KEY = "jobtrack.oauthPending";

chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.create({
    id: "jobtrack-add",
    title: chrome.i18n.getMessage("contextMenuTitle") || "加入投递台账",
    contexts: ["page", "link", "selection"]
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
    height: 640
  });
});

// ---------- OAuth 2.1 单点登录（主浏览器标签页 + 后台换取令牌） ----------

function notifyExtensionPages(message) {
  try {
    const result = chrome.runtime.sendMessage(message);
    if (result && typeof result.catch === "function") {
      result.catch(() => {});
    }
  } catch {
    // 没有打开的扩展页面时忽略。
  }
}

async function startOAuth(message) {
  const serverUrl = String(message.serverUrl || "").replace(/\/+$/, "");
  if (!serverUrl) {
    throw new Error("server_required");
  }
  const authorizeUrl = new URL(serverUrl + "/oauth2/authorize");
  authorizeUrl.searchParams.set("response_type", "code");
  authorizeUrl.searchParams.set("client_id", message.clientId || "resumetrail-extension");
  authorizeUrl.searchParams.set("redirect_uri", message.redirectUri);
  authorizeUrl.searchParams.set("scope", message.scope
    || "dashboard applications resumes job_fairs shares statistics trash");
  authorizeUrl.searchParams.set("state", message.state);
  authorizeUrl.searchParams.set("code_challenge", await pkceChallenge(message.verifier));
  authorizeUrl.searchParams.set("code_challenge_method", "S256");

  await chrome.storage.local.set({
    [PENDING_KEY]: {
      requestId: message.requestId,
      state: message.state,
      verifier: message.verifier,
      redirectUri: message.redirectUri,
      serverUrl,
      clientId: message.clientId || "resumetrail-extension",
      createdAt: Date.now(),
    },
  });
  // 在主浏览器的普通标签页中打开授权页，不使用独立授权弹窗。
  const tab = await chrome.tabs.create({ url: authorizeUrl.toString(), active: true });
  return { started: true, tabId: tab && tab.id };
}

async function pkceChallenge(verifier) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(verifier));
  const bytes = new Uint8Array(digest);
  let binary = "";
  for (const byte of bytes) {
    binary += String.fromCharCode(byte);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

async function exchangeToken(pending, code) {
  const form = new URLSearchParams();
  form.set("grant_type", "authorization_code");
  form.set("code", code);
  form.set("redirect_uri", pending.redirectUri);
  form.set("client_id", pending.clientId);
  form.set("code_verifier", pending.verifier);
  let response;
  try {
    response = await fetch(pending.serverUrl + "/oauth2/token", {
      method: "POST",
      headers: {
        "Content-Type": "application/x-www-form-urlencoded",
        Accept: "application/json",
      },
      body: form.toString(),
    });
  } catch {
    throw new Error("network_error");
  }
  let payload = null;
  try {
    payload = await response.json();
  } catch {
    payload = null;
  }
  if (!response.ok || !payload || !payload.access_token) {
    const failure = new Error(
      (payload && (payload.error_description || payload.error)) || "token_exchange_failed",
    );
    failure.code = payload && payload.error;
    throw failure;
  }
  return {
    token: payload.access_token,
    tokenType: payload.token_type || "Bearer",
    expiresIn: payload.expires_in,
    scope: payload.scope,
  };
}

async function handleExternalCallback(message, sender) {
  const stored = await chrome.storage.local.get(PENDING_KEY);
  const pending = stored[PENDING_KEY];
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
      [CODE_KEY]: "",
    });
    await chrome.storage.local.remove(PENDING_KEY);
    notifyExtensionPages({
      type: "jobtrack:oauth-result",
      requestId: pending.requestId,
      ok: true,
      token: token.token,
      tokenType: token.tokenType,
      expiresIn: token.expiresIn,
      scope: token.scope,
    });
    return { ok: true };
  } catch (error) {
    await chrome.storage.local.remove(PENDING_KEY);
    notifyExtensionPages({
      type: "jobtrack:oauth-result",
      requestId: pending.requestId,
      ok: false,
      error: error && error.message ? error.message : "token_exchange_failed",
      code: error && error.code,
    });
    return { ok: false, error: error && error.message ? error.message : "token_exchange_failed" };
  }
}

chrome.runtime.onMessage.addListener((message, sender, sendResponse) => {
  if (!message || message.type !== "jobtrack:oauth-start") {
    return undefined;
  }
  startOAuth(message)
    .then((result) => sendResponse(result))
    .catch((error) => {
      notifyExtensionPages({
        type: "jobtrack:oauth-result",
        requestId: message.requestId,
        ok: false,
        error: error && error.message ? error.message : "oauth_failed",
      });
      sendResponse({ started: false, error: error && error.message ? error.message : "oauth_failed" });
    });
  return true;
});

async function handleExternalLogout() {
  const stored = await chrome.storage.local.get([SSO_TOKEN_KEY, SERVER_KEY]);
  const token = stored[SSO_TOKEN_KEY];
  const serverUrl = String(stored[SERVER_KEY] || "").replace(/\/+$/, "");
  if (token && serverUrl) {
    try {
      await fetch(serverUrl + "/api/oauth/logout", {
        method: "POST",
        headers: {
          Accept: "application/json",
          Authorization: `Bearer ${token}`,
        },
      });
    } catch {
      // 网络异常时仍清理本地保存的 OAuth 令牌。
    }
  }
  await chrome.storage.local.remove([SSO_TOKEN_KEY, PENDING_KEY]);
  notifyExtensionPages({ type: "jobtrack:oauth-logged-out" });
  return { ok: true };
}

// 接收 React 页面 / 回调页通过 chrome.runtime.sendMessage 发来的授权码、退出、关闭页面请求。
chrome.runtime.onMessageExternal.addListener((message, sender, sendResponse) => {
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
    chrome.tabs.remove(tabId)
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
  handleExternalCallback(message, sender)
    .then((result) => sendResponse(result))
    .catch((error) => sendResponse({
      ok: false,
      error: error && error.message ? error.message : "oauth_failed",
    }));
  return true;
});
