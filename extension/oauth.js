(function () {
  const CLIENT_ID = "resumetrail-extension";
  const SCOPE = "dashboard applications resumes job_fairs shares statistics trash";
  const CALLBACK_PATH = "/api/oauth/browser-callback";
  const VALIDATE_PATH = "/api/oauth/validate";

  function normalizeServer(serverUrl) {
    return String(serverUrl || "").replace(/\/+$/, "");
  }

  function base64Url(bytes) {
    let binary = "";
    const list = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
    for (const byte of list) {
      binary += String.fromCharCode(byte);
    }
    return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
  }

  function randomString(length = 64) {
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

  async function pkceChallenge(verifier) {
    const data = new TextEncoder().encode(verifier);
    const digest = await crypto.subtle.digest("SHA-256", data);
    return base64Url(digest);
  }

  function sendRuntimeMessage(message) {
    return new Promise((resolve, reject) => {
      try {
        chrome.runtime.sendMessage(message, (response) => {
          const error = chrome.runtime.lastError;
          if (error) {
            reject(new Error(error.message || "runtime_message_failed"));
            return;
          }
          resolve(response);
        });
      } catch (error) {
        reject(error);
      }
    });
  }

  /**
   * OAuth 2.1 Authorization Code + PKCE 单点登录：
   * 在用户主浏览器的普通标签页中打开授权页（不是独立授权窗口），
   * 用户完成登录 / 2FA / 授权确认后，React 回调页通知扩展后台用授权码换取 JWT。
   */
  async function login(serverUrl) {
    const base = normalizeServer(serverUrl);
    if (!base) {
      throw new Error("server_required");
    }
    const verifier = randomString(64);
    const challenge = await pkceChallenge(verifier);
    const state = randomString(32);
    const requestId = randomString(24);
    const redirectUri = base + CALLBACK_PATH;

    return new Promise((resolve, reject) => {
      let settled = false;
      const cleanup = () => {
        chrome.runtime.onMessage.removeListener(onMessage);
      };
      const finish = (callback, value) => {
        if (settled) return;
        settled = true;
        cleanup();
        callback(value);
      };
      const onMessage = (message) => {
        if (!message || message.type !== "jobtrack:oauth-result"
            || message.requestId !== requestId) {
          return;
        }
        if (message.ok) {
          finish(resolve, {
            token: message.token,
            tokenType: message.tokenType || "Bearer",
            expiresIn: message.expiresIn,
            scope: message.scope || SCOPE,
          });
          return;
        }
        const failure = new Error(message.error || "oauth_failed");
        failure.code = message.code;
        finish(reject, failure);
      };
      chrome.runtime.onMessage.addListener(onMessage);
      sendRuntimeMessage({
        type: "jobtrack:oauth-start",
        serverUrl: base,
        requestId,
        state,
        verifier,
        redirectUri,
        scope: SCOPE,
        clientId: CLIENT_ID,
      }).catch((error) => finish(reject, error));
    });
  }

  /** 退出单点登录：携带 OAuth 访问令牌请求后端删除 OAuth 会话与登录会话，令牌立即失效。 */
  async function logout(serverUrl, token) {
    const base = normalizeServer(serverUrl);
    try {
      const response = await fetch(base + "/api/oauth/logout", {
        method: "POST",
        headers: {
          Accept: "application/json",
          Authorization: `Bearer ${token}`,
        },
      });
      let payload = null;
      try {
        payload = await response.json();
      } catch {
        payload = null;
      }
      const envelope = payload && typeof payload.code === "number" ? payload : null;
      return {
        ok: response.ok,
        status: response.status,
        message: envelope ? envelope.message : null,
        data: envelope ? (envelope.data ?? null) : payload,
      };
    } catch (error) {
      return { ok: false, status: 0, message: error && error.message ? error.message : "network_error" };
    }
  }

  /** 调用后端校验单点登录令牌，后端会同时校验 Redis 中的 OAuth 会话与登录会话。 */
  async function validate(serverUrl, token) {
    const base = normalizeServer(serverUrl);
    let response;
    try {
      response = await fetch(base + VALIDATE_PATH, {
        method: "POST",
        headers: { "Content-Type": "application/json", Accept: "application/json" },
        body: JSON.stringify({ token }),
      });
    } catch (error) {
      error.network = true;
      throw error;
    }
    let payload = null;
    try {
      payload = await response.json();
    } catch {
      payload = null;
    }
    const envelope = payload && typeof payload.code === "number" ? payload : null;
    return {
      status: response.status,
      code: envelope ? envelope.code : response.status,
      message: envelope ? envelope.message : null,
      data: envelope ? (envelope.data ?? null) : payload,
    };
  }

  window.JobTrackOAuth = {
    CLIENT_ID,
    SCOPE,
    login,
    logout,
    validate,
  };
})();
