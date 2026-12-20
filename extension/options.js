const DEFAULT_PORT = "18080";
const SERVER_KEY = "jobtrack.serverUrl";
const CODE_KEY = "jobtrack.accessCode";
const SSO_TOKEN_KEY = "jobtrack.ssoToken";
const ENVS_KEY = "jobtrack.serverProfiles";
const ACTIVE_ENV_KEY = "jobtrack.activeProfileId";
const REQUEST_ID_HEADER = "X-Request-Id";

const JT = window.JobTrackI18n;
const t = (key, vars) => JT.t(key, vars);

const ENV_STATUS_KEYS = {
  idle: "options.envStatusIdle",
  testing: "options.envStatusTesting",
  ok: "options.envStatusOk",
  fail: "options.envStatusFail",
};

/** 生成防重复提交的 UUID；扩展页面属于安全上下文，优先使用原生实现。 */
function newRequestId() {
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

const state = {
  serverUrl: "http://127.0.0.1:18080",
  accessCode: "",
  ssoToken: "",
  ssoInfo: null,
  environments: [],
  activeEnvId: "",
  envStatus: {},
};

const $ = (id) => document.getElementById(id);

function normalizeHost(value) {
  let base = String(value || "").trim();
  base = base.replace(/^[a-z][a-z0-9+.-]*:\/\//i, "").replace(/\/.*$/, "").replace(/:\d+$/, "");
  return base;
}

function parsePortValue(value) {
  const text = String(value ?? "").trim();
  if (!/^\d+$/.test(text)) return "";
  const num = Number(text);
  return num >= 1 && num <= 65535 ? String(num) : "";
}

function normalizeServer(host, port) {
  const base = normalizeHost(host) || "127.0.0.1";
  const value = parsePortValue(port) || String(port || "").trim() || DEFAULT_PORT;
  return `http://${base}:${value}`;
}

function parseServer(url) {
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

function newEnvId() {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  return `env-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

function setStatus(text, ok = true) {
  const node = $("status");
  node.textContent = "";
  const dot = document.createElement("span");
  dot.className = "dot";
  dot.style.background = ok ? "#7fb88a" : "#c2703d";
  node.appendChild(dot);
  node.appendChild(document.createTextNode(text));
}

function showError(message) {
  const node = $("connect-error");
  node.textContent = message || "";
  node.hidden = !message;
}

function showEnvError(message) {
  const node = $("env-error");
  node.textContent = message || "";
  node.hidden = !message;
}

function scopeLabel(scope) {
  if (scope === "read") return t("popup.scopeRead");
  if (scope === "write") return t("popup.scopeWrite");
  return t("popup.scopeReadwrite");
}

function envStatusOf(id) {
  return state.envStatus[id] || "idle";
}

function setEnvStatus(id, status) {
  state.envStatus[id] = status;
  renderEnvs();
}

async function persistEnvs() {
  await chrome.storage.local.set({
    [ENVS_KEY]: state.environments,
    [ACTIVE_ENV_KEY]: state.activeEnvId,
  });
}

function updateCurrentEnvDisplay() {
  const env = state.environments.find((item) => item.id === state.activeEnvId);
  const nameNode = $("current-env-name");
  nameNode.textContent = env ? env.name : t("options.currentEnvPlaceholder");
  const display = nameNode.closest(".current-env-display");
  if (display) {
    display.classList.toggle("has-env", Boolean(env));
  }
}

function renderEnvs() {
  const list = $("env-list");
  if (!list) return;
  list.innerHTML = "";
  updateCurrentEnvDisplay();

  const envs = state.environments;
  $("env-empty").hidden = envs.length > 0;

  for (const env of envs) {
    const statusKey = envStatusOf(env.id);
    const used = env.id === state.activeEnvId;
    const row = document.createElement("div");
    row.className = `env-row${used ? " is-active" : ""}`;
    row.dataset.id = env.id;
    row.tabIndex = 0;
    row.setAttribute("role", "button");
    row.title = t("options.envRowTestTitle");

    const name = document.createElement("span");
    name.className = "env-name";
    name.textContent = env.name;

    const host = document.createElement("span");
    host.className = "env-host";
    host.textContent = env.host;
    host.title = env.host;

    const port = document.createElement("span");
    port.className = "env-port";
    port.textContent = env.port;

    const status = document.createElement("span");
    status.className = `env-status is-${statusKey}`;
    const dot = document.createElement("span");
    dot.className = "dot";
    const statusText = document.createElement("span");
    statusText.textContent = t(ENV_STATUS_KEYS[statusKey] || ENV_STATUS_KEYS.idle);
    status.appendChild(dot);
    status.appendChild(statusText);

    const remove = document.createElement("button");
    remove.type = "button";
    remove.className = "env-remove";
    remove.title = t("options.envDeleteTitle");
    remove.setAttribute("aria-label", `${t("options.envDeleteTitle")} ${env.name}`);
    remove.textContent = "×";
    remove.addEventListener("click", (event) => {
      event.stopPropagation();
      void deleteEnv(env.id);
    });

    const check = document.createElement("button");
    check.type = "button";
    check.className = `env-check${used ? " is-active" : ""}`;
    check.title = used ? t("options.envCheckUsedTitle") : t("options.envCheckUseTitle");
    check.setAttribute(
      "aria-label",
      used ? t("options.envCheckUsedTitle") : t("options.envCheckUseTitle"),
    );
    check.textContent = "✓";
    check.addEventListener("click", (event) => {
      event.stopPropagation();
      void useEnv(env.id);
    });

    row.appendChild(name);
    row.appendChild(host);
    row.appendChild(port);
    row.appendChild(status);
    row.appendChild(remove);
    row.appendChild(check);
    row.addEventListener("click", () => void testEnv(env.id));
    row.addEventListener("keydown", (event) => {
      if (event.key === "Enter" || event.key === " ") {
        event.preventDefault();
        void testEnv(env.id);
      }
    });
    list.appendChild(row);
  }
}

async function testServer(host, port) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 5000);
  try {
    const response = await fetch(`${normalizeServer(host, port)}/api/health`, {
      headers: { Accept: "application/json" },
      cache: "no-store",
      signal: controller.signal,
    });
    return response.ok;
  } catch {
    return false;
  } finally {
    clearTimeout(timer);
  }
}

async function testEnv(id) {
  const env = state.environments.find((item) => item.id === id);
  if (!env) return;
  setEnvStatus(id, "testing");
  const ok = await testServer(env.host, env.port);
  if (!state.environments.some((item) => item.id === id)) return;
  setEnvStatus(id, ok ? "ok" : "fail");
}

async function useEnv(id) {
  const env = state.environments.find((item) => item.id === id);
  if (!env) return;

  state.activeEnvId = env.id;
  state.serverUrl = normalizeServer(env.host, env.port);
  $("open-web").href = state.serverUrl;
  showError("");
  setEnvStatus(env.id, "testing");
  await persistEnvs();
  try {
    await chrome.storage.local.set({ [SERVER_KEY]: state.serverUrl });
  } catch {
    // 忽略存储异常，继续测试连接。
  }

  const ok = await testServer(env.host, env.port);
  if (!state.environments.some((item) => item.id === id)) return;
  if (!ok) {
    setEnvStatus(id, "fail");
    setStatus(t("options.msgSwitchedFail", { name: env.name }), false);
    return;
  }
  setEnvStatus(id, "ok");
  if (state.ssoToken) {
    const data = await validateSso(state.ssoToken, true);
    setEnvStatus(env.id, data ? "ok" : "fail");
  } else if (state.accessCode) {
    await validate(true);
  } else {
    setStatus(t("options.msgSwitchedOk", { name: env.name }), true);
  }
}

async function deleteEnv(id) {
  const wasActive = state.activeEnvId === id;
  state.environments = state.environments.filter((env) => env.id !== id);
  delete state.envStatus[id];
  if (wasActive) {
    const next = state.environments[0];
    state.activeEnvId = next ? next.id : "";
    if (next) {
      state.serverUrl = normalizeServer(next.host, next.port);
      $("open-web").href = state.serverUrl;
      await chrome.storage.local.set({ [SERVER_KEY]: state.serverUrl });
    }
  }
  await persistEnvs();
  renderEnvs();
}

function openEnvForm() {
  $("env-form").hidden = false;
  $("env-add-toggle").hidden = true;
  showEnvError("");
  $("env-name").value = "";
  const active = state.environments.find((env) => env.id === state.activeEnvId);
  if (active) {
    if (!$("env-host").value) $("env-host").value = active.host;
    if (!$("env-port").value) $("env-port").value = active.port;
  }
  $("env-name").focus();
}

function closeEnvForm() {
  $("env-form").hidden = true;
  $("env-add-toggle").hidden = false;
  showEnvError("");
}

async function addEnv(event) {
  event.preventDefault();
  const name = $("env-name").value.trim();
  const host = normalizeHost($("env-host").value);
  const port = parsePortValue($("env-port").value);

  if (!name) {
    showEnvError(t("options.envErrNameRequired"));
    $("env-name").focus();
    return;
  }
  if (!host) {
    showEnvError(t("options.envErrHostRequired"));
    $("env-host").focus();
    return;
  }
  if (!port) {
    showEnvError(t("options.envErrPortInvalid"));
    $("env-port").focus();
    return;
  }
  if (state.environments.some((env) => env.name === name)) {
    showEnvError(t("options.envErrNameExists"));
    $("env-name").focus();
    return;
  }

  const env = {
    id: newEnvId(),
    name,
    host,
    port,
  };
  state.environments.push(env);
  state.envStatus[env.id] = "idle";
  await persistEnvs();
  renderEnvs();
  closeEnvForm();
}

async function load() {
  await JT.init();
  $("language-select").value = JT.getLocale();

  const stored = await chrome.storage.local.get([
    SERVER_KEY,
    CODE_KEY,
    SSO_TOKEN_KEY,
    ENVS_KEY,
    ACTIVE_ENV_KEY,
  ]);
  state.serverUrl = stored[SERVER_KEY] || state.serverUrl;
  state.accessCode = stored[CODE_KEY] || "";
  state.ssoToken = stored[SSO_TOKEN_KEY] || "";

  const hasEnvStore = Array.isArray(stored[ENVS_KEY]);
  const rawEnvs = hasEnvStore ? stored[ENVS_KEY] : [];
  state.environments = rawEnvs
    .map((item) => {
      if (!item || typeof item !== "object") return null;
      const name = String(item.name || "").trim();
      const host = normalizeHost(item.host || "");
      const port = parsePortValue(item.port) || DEFAULT_PORT;
      if (!name || !host) return null;
      return { id: String(item.id || newEnvId()), name, host, port };
    })
    .filter(Boolean);

  if (!hasEnvStore) {
    const { host, port } = parseServer(state.serverUrl);
    const env = { id: newEnvId(), name: t("options.defaultEnv"), host, port };
    state.environments = [env];
    state.activeEnvId = env.id;
    await persistEnvs();
  } else {
    state.activeEnvId = stored[ACTIVE_ENV_KEY] || "";
    if (!state.environments.some((env) => env.id === state.activeEnvId)) {
      state.activeEnvId = "";
    }
  }

  const active = state.environments.find((env) => env.id === state.activeEnvId);
  if (active) {
    state.serverUrl = normalizeServer(active.host, active.port);
    $("open-web").href = state.serverUrl;
    await chrome.storage.local.set({ [SERVER_KEY]: state.serverUrl });
  } else {
    $("open-web").href = state.serverUrl;
  }

  $("access-code").value = state.accessCode;
  renderEnvs();
  updateAuthView();

  if (state.ssoToken) {
    const data = await validateSso(state.ssoToken, false);
    if (state.activeEnvId) {
      setEnvStatus(state.activeEnvId, data ? "ok" : "fail");
    }
  } else if (state.accessCode) {
    const ok = await validate(true);
    if (state.activeEnvId) {
      setEnvStatus(state.activeEnvId, ok ? "ok" : "fail");
    }
  }
}

function resourceLabels(resources) {
  const keys = {
    dashboard: "options.ssoResourceDashboard",
    applications: "options.ssoResourceApplications",
    resumes: "options.ssoResourceResumes",
    job_fairs: "options.ssoResourceJobFairs",
    shares: "options.ssoResourceShares",
    statistics: "options.ssoResourceStatistics",
    trash: "options.ssoResourceTrash",
    profile: "options.ssoResourceProfile",
  };
  const list = Array.isArray(resources) ? resources : [];
  const labels = list.map((item) => (keys[item] ? t(keys[item]) : item));
  return labels.length ? labels.join("、") : "—";
}

function renderSsoInfo(data) {
  if (!data) return;
  const name = data.displayName || data.username || "—";
  const initial = name && name !== "—" ? Array.from(String(name))[0] : "?";
  $("sso-avatar").textContent = initial;
  $("sso-account").textContent = name;
  $("sso-username").textContent = data.username ? `@${data.username}` : "";
  $("sso-expires").textContent = data.expiresOn
    ? data.expiresOn
    : t("options.ssoInfoNever");
  $("sso-resources").textContent = resourceLabels(data.resources);
}

/**
 * 单点登录成功时只展示账号与服务基本信息，隐藏单点登录按钮、授权码输入与校验区域；
 * 未登录单点登录时展示单点登录 / 授权码二选一入口。
 */
function updateAuthView() {
  const connected = Boolean(state.ssoToken && state.ssoInfo);
  $("sso-info").hidden = !connected;
  $("sso-panel").hidden = connected;
  $("auth-divider").hidden = connected;
  $("connect-form").hidden = connected;
  $("clear").hidden = connected;
  $("status").hidden = connected;
  $("connect-error").hidden = connected || !$("connect-error").textContent;
  if (connected) {
    renderSsoInfo(state.ssoInfo);
  }
}

async function validateSso(token, silent = false) {
  try {
    const result = await window.JobTrackOAuth.validate(state.serverUrl, token);
    const data = result.data;
    if (!result.data || !result.data.valid) {
      const reason = data && data.reason;
      let message = t("common.msgSsoInvalid");
      if (reason === "banned") {
        message = t("common.msgBanned");
      } else if (result.status === 410 || reason === "expired") {
        message = t("common.msgSsoExpired");
      } else if (result.status === 403 || reason === "disabled") {
        message = data && data.message ? data.message : t("common.msgSsoInvalid");
      } else if (result.status >= 500) {
        message = t("common.msgValidateFailed");
      }
      state.ssoInfo = null;
      updateAuthView();
      if (!silent) {
        showError(message);
        setStatus(message, false);
      }
      return null;
    }
    showError("");
    state.ssoInfo = data;
    updateAuthView();
    const line = t("options.msgSsoConnectedLine", {
      account: data.displayName || data.username,
    });
    const expiry = data.expiresOn ? t("options.msgExpiresOn", { date: data.expiresOn }) : "";
    setStatus(line + expiry, true);
    return data;
  } catch {
    state.ssoInfo = null;
    updateAuthView();
    if (!silent) {
      showError(t("common.msgOffline"));
      setStatus(t("common.msgOffline"), false);
    }
    return null;
  }
}

async function startSsoLogin() {
  showError("");
  const env = state.environments.find((item) => item.id === state.activeEnvId);
  if (!env) {
    showError(t("options.needEnv"));
    return;
  }
  state.serverUrl = normalizeServer(env.host, env.port);
  $("open-web").href = state.serverUrl;
  const button = $("sso-login");
  button.disabled = true;
  button.textContent = t("options.ssoLoggingIn");
  setStatus(t("options.ssoLoggingIn"), true);
  try {
    const result = await window.JobTrackOAuth.login(state.serverUrl);
    const data = await validateSso(result.token, false);
    if (!data) {
      return;
    }
    state.ssoToken = result.token;
    state.accessCode = "";
    $("access-code").value = "";
    await chrome.storage.local.set({
      [SERVER_KEY]: state.serverUrl,
      [SSO_TOKEN_KEY]: state.ssoToken,
      [CODE_KEY]: "",
      [ACTIVE_ENV_KEY]: state.activeEnvId,
    });
    state.envStatus[env.id] = "ok";
    renderEnvs();
    updateAuthView();
    setStatus(`${$("status").textContent} · ${t("options.ssoLoginSuccess")}`, true);
  } catch (error) {
    if (error && error.message === "auth_cancelled") {
      setStatus(t("options.ssoCancelled"), false);
      return;
    }
    const detail = error && error.message ? ` (${error.message})` : "";
    showError(t("options.ssoFailed") + detail);
    setStatus(t("options.ssoFailed"), false);
  } finally {
    button.disabled = false;
    button.textContent = "";
    const badge = document.createElement("span");
    badge.className = "sso-badge";
    badge.textContent = "OAUTH2.1";
    const label = document.createElement("span");
    label.textContent = t("options.ssoLogin");
    button.appendChild(badge);
    button.appendChild(label);
  }
}

async function validate(silent = false) {
  const code = $("access-code").value.trim();
  if (!code) {
    setStatus(t("common.msgCodeRequired"), false);
    return false;
  }
  try {
    const response = await fetch(`${state.serverUrl}/api/tokens/validate`, {
      method: "POST",
      headers: { "Content-Type": "application/json", [REQUEST_ID_HEADER]: newRequestId() },
      body: JSON.stringify({ code }),
    });
    let payload = null;
    try {
      payload = await response.json();
    } catch {
      payload = null;
    }
    const envelope = payload && typeof payload.code === "number" ? payload : null;
    const data = envelope ? envelope.data : payload;
    if (!response.ok || !data || !data.valid) {
      let message;
      const reason = data && data.reason;
      if (!response.ok || reason || !data) {
        if (reason === "banned") {
          message = t("common.msgBanned");
        } else if (response.status === 410 || reason === "expired") {
          message = t("common.msgExpired");
        } else if (response.status === 403 || reason === "disabled") {
          message = t("common.msgDisabled");
        } else if (response.status === 400) {
          message = t("common.msgInvalidShort");
        } else if (response.status >= 500) {
          message = t("common.msgValidateFailed");
        } else {
          message = t("common.msgInvalidCode");
        }
      } else {
        message = t("common.msgInvalidCode");
      }
      if (!silent) {
        showError(message);
        setStatus(message, false);
      }
      return false;
    }
    if (data.scope !== "read" && data.scope !== "readwrite") {
      showError(t("common.msgWriteOnlyConnect"));
      setStatus(t("options.msgOnlyWriteInvalid"), false);
      return false;
    }
    showError("");
    const line = t("options.msgConnectedLine", {
      account: data.displayName || data.username,
      scope: scopeLabel(data.scope),
    });
    const expiry = data.expiresOn
      ? t("options.msgExpiresOn", { date: data.expiresOn })
      : t("options.msgLongTerm");
    setStatus(line + expiry, true);
    return true;
  } catch {
    if (!silent) {
      showError(t("common.msgOffline"));
    }
    setStatus(t("common.msgOffline"), false);
    return false;
  }
}

async function save(event) {
  event.preventDefault();
  showError("");
  const env = state.environments.find((item) => item.id === state.activeEnvId);
  if (!env) {
    showError(t("options.needEnv"));
    return;
  }
  state.serverUrl = normalizeServer(env.host, env.port);
  state.accessCode = $("access-code").value.trim();
  $("open-web").href = state.serverUrl;

  const ok = await validate();
  if (!ok) {
    return;
  }
  state.ssoToken = "";
  state.ssoInfo = null;
  await chrome.storage.local.set({
    [SERVER_KEY]: state.serverUrl,
    [CODE_KEY]: state.accessCode,
    [SSO_TOKEN_KEY]: "",
    [ACTIVE_ENV_KEY]: state.activeEnvId,
  });
  updateAuthView();
  state.envStatus[env.id] = "ok";
  renderEnvs();
  setStatus(`${$("status").textContent} · ${t("common.saved")}`, true);
}

$("connect-form").addEventListener("submit", save);
$("sso-login").addEventListener("click", () => void startSsoLogin());
$("sso-clear").addEventListener("click", async () => {
  const token = state.ssoToken;
  const serverUrl = state.serverUrl;
  const button = $("sso-clear");
  button.disabled = true;
  button.textContent = t("options.ssoLoggingOut");
  let result = null;
  try {
    if (token) {
      result = await window.JobTrackOAuth.logout(serverUrl, token);
    }
  } finally {
    state.ssoToken = "";
    state.ssoInfo = null;
    await chrome.storage.local.set({ [SSO_TOKEN_KEY]: "" });
    updateAuthView();
    const cleared = !result || result.ok || result.status === 401;
    showError("");
    setStatus(cleared ? t("options.ssoCleared") : t("options.ssoLogoutFailed"), cleared);
    button.disabled = false;
    button.textContent = t("options.ssoLogout");
  }
});
$("env-add-toggle").addEventListener("click", openEnvForm);
$("env-cancel").addEventListener("click", closeEnvForm);
$("env-form").addEventListener("submit", addEnv);
$("language-select").addEventListener("change", async (event) => {
  await JT.setLocale(event.target.value);
  window.location.reload();
});
$("clear").addEventListener("click", async () => {
  state.accessCode = "";
  $("access-code").value = "";
  await chrome.storage.local.set({ [CODE_KEY]: "" });
  showError("");
  setStatus(t("options.msgCleared"), false);
});
chrome.runtime.onMessage.addListener((message) => {
  if (!message || message.type !== "jobtrack:oauth-logged-out") return;
  state.ssoToken = "";
  state.ssoInfo = null;
  updateAuthView();
  showError("");
  setStatus(t("options.ssoCleared"), false);
});

void load();
