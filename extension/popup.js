const DEFAULT_HOST = "http://127.0.0.1";
const DEFAULT_PORT = "18080";
const SERVER_KEY = "jobtrack.serverUrl";
const CODE_KEY = "jobtrack.accessCode";
const SSO_TOKEN_KEY = "jobtrack.ssoToken";
const CATEGORY_KEY = "jobtrack.defaultCategory";
const DRAFT_KEY = "jobtrack.entryDraft";
const ENVS_KEY = "jobtrack.serverProfiles";
const ACTIVE_ENV_KEY = "jobtrack.activeProfileId";
const REQUEST_ID_HEADER = "X-Request-Id";
const PAGE_PARAMS = new URLSearchParams(window.location.search);
const IS_EMBEDDED = PAGE_PARAMS.get("embedded") === "1";
const JT = window.JobTrackI18n;
const t = (key, vars) => JT.t(key, vars);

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
  serverUrl: `${DEFAULT_HOST}:${DEFAULT_PORT}`,
  accessCode: "",
  ssoToken: "",
  activeEnvId: "",
  activeEnvName: "",
  info: null,
  defaults: null,
  category: "spring",
  serverYear: null,
};

const $ = (id) => document.getElementById(id);

function normalizeServer(host, port) {
  let base = String(host || "").trim();
  base = base.replace(/^[a-z][a-z0-9+.-]*:\/\//i, "").replace(/\/.*$/, "").replace(/:\d+$/, "");
  if (!base) base = "127.0.0.1";
  const value = (port || DEFAULT_PORT).toString().trim() || DEFAULT_PORT;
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

function showView(name) {
  $("connect-view").hidden = name !== "connect";
  $("entry-view").hidden = name !== "entry";
}

function showError(element, message) {
  if (!message) {
    element.hidden = true;
    return;
  }
  element.textContent = message;
  element.hidden = false;
}

function setOffline(offline) {
  const banner = $("offline-banner");
  if (!banner) return;
  banner.textContent = offline ? t("common.msgOffline") : "";
  banner.hidden = !offline;
}

function serverYearFrom(value) {
  const match = /^(\d{4})/.exec(String(value || ""));
  if (!match) return null;
  const year = Number(match[1]);
  return Number.isInteger(year) && year > 0 ? year : null;
}

async function refreshServerClock() {
  try {
    const response = await fetch(`${state.serverUrl}/api/health`, {
      headers: { Accept: "application/json" },
    });
    if (!response.ok) {
      setOffline(true);
      return null;
    }
    let payload = null;
    try {
      payload = await response.json();
    } catch {
      payload = null;
    }
    const data = payload && typeof payload.code === "number" ? payload.data : payload;
    const year = serverYearFrom(data && data.time);
    if (year) {
      state.serverYear = year;
      setOffline(false);
    }
    return year;
  } catch {
    setOffline(true);
    return null;
  }
}

function setToast(message, isError = false) {
  const toast = $("toast");
  toast.textContent = message;
  toast.classList.toggle("is-error", isError);
  toast.hidden = false;
  window.clearTimeout(setToast.timer);
  setToast.timer = window.setTimeout(() => {
    toast.hidden = true;
  }, 2600);
}

function newEnvId() {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  return `env-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

async function loadSettings() {
  const stored = await chrome.storage.local.get([
    SERVER_KEY,
    CODE_KEY,
    SSO_TOKEN_KEY,
    CATEGORY_KEY,
    ENVS_KEY,
    ACTIVE_ENV_KEY,
  ]);
  state.serverUrl = stored[SERVER_KEY] || state.serverUrl;
  state.accessCode = stored[CODE_KEY] || "";
  state.ssoToken = stored[SSO_TOKEN_KEY] || "";
  state.activeEnvId = stored[ACTIVE_ENV_KEY] || "";
  state.activeEnvName = "";

  const hasEnvStore = Array.isArray(stored[ENVS_KEY]);
  const envs = (hasEnvStore ? stored[ENVS_KEY] : [])
    .map((item) => {
      if (!item || typeof item !== "object") return null;
      const name = String(item.name || "").trim();
      const host = String(item.host || "").trim();
      const port = String(item.port || "").trim();
      if (!name || !host || !port) return null;
      return { id: String(item.id || newEnvId()), name, host, port };
    })
    .filter(Boolean);

  let active = envs.find((env) => env.id === state.activeEnvId);
  if (!hasEnvStore) {
    const { host, port } = parseServer(state.serverUrl);
    const env = { id: newEnvId(), name: t("options.defaultEnv"), host, port };
    active = env;
    await chrome.storage.local.set({
      [ENVS_KEY]: [env],
      [ACTIVE_ENV_KEY]: env.id,
    });
  }

  if (active) {
    state.activeEnvId = active.id;
    state.activeEnvName = active.name;
    state.serverUrl = normalizeServer(active.host, active.port);
    $("current-env").value = active.name;
  } else {
    state.activeEnvId = "";
    state.activeEnvName = "";
    $("current-env").value = "";
  }
  $("access-code").value = state.accessCode;
  return stored;
}

function credential() {
  return state.ssoToken || state.accessCode;
}

async function api(path, options = {}) {
  const headers = { Accept: "application/json", ...(options.headers || {}) };
  const token = credential();
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  // 写请求统一携带 UUID 请求标识，后端从 X-Request-Id 读取，与唯一索引配合防重复提交。
  const method = (options.method || "GET").toUpperCase();
  const hasRequestId = Object.keys(headers)
    .some((key) => key.toLowerCase() === REQUEST_ID_HEADER.toLowerCase());
  if (["POST", "PUT", "PATCH", "DELETE"].includes(method) && !hasRequestId) {
    headers[REQUEST_ID_HEADER] = newRequestId();
  }
  let response;
  try {
    response = await fetch(`${state.serverUrl}/api${path}`, { ...options, headers });
    setOffline(false);
  } catch (error) {
    setOffline(true);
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
    ok: response.ok,
    status: response.status,
    code: envelope ? envelope.code : response.status,
    message: envelope ? envelope.message : null,
    data: envelope ? (envelope.data ?? null) : payload,
  };
}

async function validateCode(code) {
  let response;
  try {
    response = await fetch(`${state.serverUrl}/api/tokens/validate`, {
      method: "POST",
      headers: { "Content-Type": "application/json", [REQUEST_ID_HEADER]: newRequestId() },
      body: JSON.stringify({ code }),
    });
    setOffline(false);
  } catch (error) {
    setOffline(true);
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

async function validateSsoCredential(token) {
  let result;
  try {
    result = await window.JobTrackOAuth.validate(state.serverUrl, token);
    setOffline(false);
  } catch (error) {
    setOffline(true);
    throw error;
  }
  return result;
}

async function validateCredential(value) {
  const token = String(value || "").trim();
  if (token.startsWith("rt_")) {
    return validateCode(token);
  }
  return validateSsoCredential(token);
}

function validateSsoMessage(result) {
  const reason = result.data && result.data.reason;
  if (reason === "banned") {
    return t("common.msgBanned");
  }
  if (result.status === 410 || reason === "expired") {
    return t("common.msgSsoExpired");
  }
  if (result.status === 403 || reason === "disabled") {
    return (result.data && result.data.message) || t("common.msgSsoInvalid");
  }
  if (result.status === 503 || reason === "maintenance") {
    return t("common.msgValidateFailed");
  }
  if (result.status === 400) {
    return t("common.msgInvalidShort");
  }
  return t("common.msgSsoInvalid");
}

function validateMessage(result) {
  const reason = result.data && result.data.reason;
  if (reason === "banned") {
    return t("common.msgBanned");
  }
  if (result.status === 410 || reason === "expired") {
    return t("common.msgExpired");
  }
  if (result.status === 403 || reason === "disabled") {
    return t("common.msgDisabled");
  }
  if (result.status === 401 || reason === "invalid") {
    return t("common.msgInvalidCode");
  }
  if (result.status === 400) {
    return t("common.msgInvalidShort");
  }
  return t("common.msgValidateFailed");
}

function scopeLabel(scope) {
  if (scope === "read") return t("popup.scopeRead");
  if (scope === "write") return t("popup.scopeWrite");
  return t("popup.scopeReadwrite");
}

function applyScope() {
  const scope = state.info ? state.info.scope : "";
  const readOnly = scope === "read";
  $("account-scope").hidden = !scope;
  $("account-scope").textContent = scopeLabel(scope);
  $("read-only-note").hidden = !readOnly;
  $("submit").disabled = readOnly;
}

function applyCategory() {
  for (const button of document.querySelectorAll("#category-pills button")) {
    button.classList.toggle("is-active", button.dataset.value === state.category);
  }
}

function selectCategory(value, persist = true) {
  state.category = value || "spring";
  applyCategory();
  if (persist) {
    saveDraft();
  }
}

function normalizeDraft(value) {
  if (!value || typeof value !== "object") return null;
  return {
    company: typeof value.company === "string" ? value.company : "",
    link: typeof value.link === "string" ? value.link : "",
    category: typeof value.category === "string" ? value.category : "",
  };
}

function readLocalDraft() {
  try {
    const raw = window.localStorage.getItem(DRAFT_KEY);
    if (!raw) return null;
    return normalizeDraft(JSON.parse(raw));
  } catch {
    return null;
  }
}

async function readDraft() {
  const local = readLocalDraft();
  if (local) return local;
  try {
    const stored = await chrome.storage.local.get(DRAFT_KEY);
    const mirrored = normalizeDraft(stored[DRAFT_KEY]);
    if (mirrored) {
      try {
        window.localStorage.setItem(DRAFT_KEY, JSON.stringify(mirrored));
      } catch {
        // 忽略 localStorage 不可用的情况，仍可从扩展存储恢复。
      }
    }
    return mirrored;
  } catch {
    return null;
  }
}

function saveDraft() {
  const draft = {
    company: $("company").value,
    link: $("link").value,
    category: state.category,
  };
  try {
    window.localStorage.setItem(DRAFT_KEY, JSON.stringify(draft));
  } catch {
    // 忽略 localStorage 不可用的情况。
  }
  try {
    void chrome.storage.local.set({ [DRAFT_KEY]: draft });
  } catch {
    // 忽略存储异常。
  }
}

async function applyDraft() {
  const draft = await readDraft();
  if (!draft) {
    applyCategory();
    return;
  }
  $("company").value = draft.company;
  $("link").value = draft.link;
  if (draft.category) {
    state.category = draft.category;
  }
  applyCategory();
}

async function loadDefaults() {
  try {
    const result = await api("/system/quick-entry/defaults");
    if (result.ok && result.data) {
      state.defaults = result.data;
      selectCategory(result.data.defaultCategory, false);
      const year = serverYearFrom(result.data.serverTime);
      if (year) {
        state.serverYear = year;
      }
    }
  } catch {
    applyCategory();
  }
}

function guessCompany(title) {
  if (!title) return "";
  const cleaned = title
    .replace(/招聘|校园招聘|社会招聘|职位详情|岗位详情|官网/gi, " ")
    .split(/[|｜\-–—·•_]/)
    .map((part) => part.trim())
    .filter(Boolean)[0];
  if (!cleaned) return "";
  return cleaned.length > 40 ? cleaned.slice(0, 40) : cleaned;
}

function isAppUrl(url) {
  if (!url) return false;
  try {
    const parsed = new URL(url);
    if ((parsed.hostname === "127.0.0.1" || parsed.hostname === "localhost")
        && parsed.port === "5173") {
      return true;
    }
    return parsed.origin === new URL(state.serverUrl).origin;
  } catch {
    return false;
  }
}

function fillFromQuery() {
  const link = PAGE_PARAMS.get("link");
  const title = PAGE_PARAMS.get("title");
  if (link && !isAppUrl(link)) {
    $("link").value = link;
  }
  if (title && !isAppUrl(link)) {
    $("company").value = guessCompany(title);
  }
}

async function suggestCompanies(keyword) {
  try {
    const query = keyword ? `?search=${encodeURIComponent(keyword)}` : "";
    const result = await api(`/applications/companies${query}`);
    if (result.ok && result.data) {
      const list = $("company-options");
      list.innerHTML = "";
      for (const name of result.data.items) {
        const option = document.createElement("option");
        option.value = name;
        list.appendChild(option);
      }
    }
  } catch {
    // 自动补全失败不影响提交。
  }
}

async function startEntry() {
  const info = state.info || {};
  $("account-name").textContent = info.displayName
    ? `${info.displayName} · @${info.username}`
    : info.username || t("popup.connected");
  applyScope();
  showView("entry");
  await loadDefaults();
  await applyDraft();
  await suggestCompanies("");
  const focusTarget = state.info && state.info.scope === "read" ? $("link") : $("company");
  focusTarget.focus();
}

async function handleConnect(event) {
  event.preventDefault();
  const error = $("connect-error");
  showError(error, "");
  if (!state.activeEnvId) {
    showError(error, t("options.needEnv"));
    return;
  }
  const button = $("connect-submit");
  button.disabled = true;
  try {
    const code = $("access-code").value.trim();
    if (!code) {
      showError(error, t("common.msgCodeRequired"));
      return;
    }
    const result = await validateCode(code);
    if (!result.data || !result.data.valid) {
      showError(error, validateMessage(result));
      return;
    }
    if (result.data.scope !== "read" && result.data.scope !== "readwrite") {
      showError(error, t("common.msgWriteOnlyConnect"));
      return;
    }
    state.accessCode = code;
    state.ssoToken = "";
    state.info = result.data;
    await chrome.storage.local.set({
      [SERVER_KEY]: state.serverUrl,
      [CODE_KEY]: state.accessCode,
      [SSO_TOKEN_KEY]: "",
    });
    await startEntry();
  } catch {
    setOffline(true);
    showError(error, t("common.msgOffline"));
  } finally {
    button.disabled = false;
  }
}

async function handleSubmit(event) {
  event.preventDefault();
  if (state.info && state.info.scope === "read") {
    setToast(t("popup.msgReadOnlySubmit"), true);
    return;
  }
  const company = $("company").value.trim();
  const link = $("link").value.trim();
  if (!company || !link) {
    setToast(t("popup.msgRequired"), true);
    return;
  }
  const button = $("submit");
  button.disabled = true;
  try {
    // 每次录入前重新校验：存在、未过期、用户可用、状态正常。
    const checked = await validateCredential(credential());
    if (!checked.data || !checked.data.valid) {
      const message = String(credential()).startsWith("rt_")
        ? validateMessage(checked)
        : validateSsoMessage(checked);
      setToast(message, true);
      showConnectView(message);
      return;
    }
    if (checked.data.scope === "read") {
      setToast(t("popup.msgReadOnlySubmit"), true);
      return;
    }
    state.info = checked.data;
    applyScope();
    // 年度以服务器时间为准；提交前重新获取，避免本机时钟偏差或跨年时归错年度。
    await refreshServerClock();
    if (!state.serverYear) {
      setOffline(true);
      setToast(t("common.msgOffline"), true);
      return;
    }
    const payload = {
      companyName: company,
      link,
      category: state.category,
      status: "screening",
      year: state.serverYear,
    };
    const result = await api("/applications", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    if (!result.ok) {
      if (result.status === 401) {
        const message = t("popup.msgRevalidate");
        setToast(message, true);
        showConnectView(message);
      } else {
        setToast(t("popup.msgSubmitFailed"), true);
      }
      return;
    }
    setToast(t("popup.msgJoined"));
    $("company").value = "";
    $("link").value = "";
    saveDraft();
    $("company").focus();
  } catch {
    setOffline(true);
    setToast(t("common.msgOffline"), true);
  } finally {
    button.disabled = false;
  }
}

function showConnectView(message) {
  showView("connect");
  showError($("connect-error"), message || "");
  $("access-code").focus();
}

async function handleSsoLogin() {
  const error = $("connect-error");
  showError(error, "");
  if (!state.activeEnvId) {
    showError(error, t("options.needEnv"));
    return;
  }
  const button = $("sso-login");
  button.disabled = true;
  try {
    const result = await window.JobTrackOAuth.login(state.serverUrl);
    const checked = await validateSsoCredential(result.token);
    if (!checked.data || !checked.data.valid) {
      showError(error, validateSsoMessage(checked));
      return;
    }
    state.ssoToken = result.token;
    state.accessCode = "";
    state.info = checked.data;
    await chrome.storage.local.set({
      [SERVER_KEY]: state.serverUrl,
      [SSO_TOKEN_KEY]: state.ssoToken,
      [CODE_KEY]: "",
    });
    await startEntry();
  } catch (caught) {
    if (caught && caught.message === "auth_cancelled") {
      showError(error, t("popup.ssoCancelled"));
      return;
    }
    setOffline(true);
    showError(error, t("common.msgOffline"));
  } finally {
    button.disabled = false;
  }
}

async function init() {
  await JT.init();
  try {
    await loadSettings();
    fillFromQuery();
  } catch {
    fillFromQuery();
    setOffline(true);
    showConnectView(t("common.msgOffline"));
    return;
  }

  const current = credential();
  if (!current) {
    showView("connect");
    // 打开弹窗时先探测服务器，无法连接时明确提示，而不是留下空白内容。
    if (state.activeEnvId) {
      await refreshServerClock();
    }
    return;
  }
  try {
    const result = await validateCredential(current);
    if (result.data && result.data.valid
        && (result.data.scope === "read" || result.data.scope === "readwrite")) {
      state.info = result.data;
      await startEntry();
      return;
    }
    showConnectView(current.startsWith("rt_") ? validateMessage(result) : validateSsoMessage(result));
  } catch {
    setOffline(true);
    showConnectView(t("common.msgOffline"));
  }
}

function notifyPanelHeight() {
  if (!IS_EMBEDDED) return;
  const height = Math.ceil(document.body.getBoundingClientRect().height);
  window.parent.postMessage({ type: "jobtrack:panel-height", height }, "*");
}

$("connect-form").addEventListener("submit", handleConnect);
if ($("sso-login")) {
  $("sso-login").addEventListener("click", () => void handleSsoLogin());
}
$("entry-form").addEventListener("submit", handleSubmit);
$("open-connect").addEventListener("click", () => showConnectView(""));
$("open-options").addEventListener("click", () => chrome.runtime.openOptionsPage());
$("close-popup").addEventListener("click", () => {
  if (!$("entry-view").hidden) {
    saveDraft();
  }
  if (IS_EMBEDDED) {
    window.parent.postMessage({ type: "jobtrack:close-panel" }, "*");
    return;
  }
  window.close();
});
$("clear").addEventListener("click", () => {
  $("company").value = "";
  $("link").value = "";
  saveDraft();
  $("company").focus();
});
for (const button of document.querySelectorAll("#category-pills button")) {
  button.addEventListener("click", () => selectCategory(button.dataset.value));
}
$("company").addEventListener("input", (event) => {
  saveDraft();
  window.clearTimeout(suggestCompanies.timer);
  suggestCompanies.timer = window.setTimeout(() => void suggestCompanies(event.target.value), 250);
});
$("link").addEventListener("input", saveDraft);
chrome.runtime.onMessage.addListener((message) => {
  if (!message || message.type !== "jobtrack:oauth-logged-out") return;
  state.ssoToken = "";
  state.info = null;
  showConnectView(t("options.ssoCleared"));
});

if (IS_EMBEDDED) {
  const observer = new ResizeObserver(() => notifyPanelHeight());
  observer.observe(document.body);
  window.addEventListener("resize", notifyPanelHeight);
  window.addEventListener("load", notifyPanelHeight);
  notifyPanelHeight();
}

void init();
