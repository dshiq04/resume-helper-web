import { useCallback, useEffect, useRef, useState } from "react";
import { Alert, App as AntdApp, Button, Spin, type InputRef } from "antd";
import { CloseOutlined, SettingOutlined } from "@ant-design/icons";
import { Route, Routes, useLocation, useNavigate } from "react-router-dom";
import { useI18n } from "../i18n";
import {
  apiRequest,
  invalidSsoResult,
  isRefreshableSsoResult,
  isTransientSsoResult,
  refreshServerClock as fetchServerClock,
  validateCode,
  validateCredential,
  validateMessage,
  validateSsoCredential,
  validateSsoMessage,
} from "../shared/api";
import {
  ACTIVE_ENV_KEY,
  CATEGORY_KEY,
  CODE_KEY,
  DEFAULT_SERVER,
  DRAFT_KEY,
  ENVS_KEY,
  SERVER_KEY,
} from "../shared/constants";
import {
  isNetworkError,
  localizeOAuthError,
  oauthErrorKey,
} from "../shared/errors";
import {
  clearCredential,
  ensureFreshCredential,
  login as oauthLogin,
  readCredential as readOAuthCredential,
  saveCredential,
} from "../shared/oauth";
import type {
  ApiResult,
  Category,
  CredentialInfo,
  EntryDraft,
  QuickEntryDefaults,
} from "../shared/types";
import {
  CATEGORIES,
  guessCompany,
  isAppUrl,
  newEnvId,
  normalizeDraft,
  normalizeProfiles,
  normalizeServer,
  parseServer,
  serverYearFrom,
} from "../shared/utils";
import { ConnectView } from "./ConnectView";
import { EntryView } from "./EntryView";
import { PopupContext, type PopupBusyKind, type PopupContextValue } from "./context";

const PAGE_PARAMS = new URLSearchParams(window.location.search);
const IS_EMBEDDED = PAGE_PARAMS.get("embedded") === "1";

async function readStoredDraft(): Promise<EntryDraft | null> {
  try {
    const raw = window.localStorage.getItem(DRAFT_KEY);
    if (raw) {
      const parsed = normalizeDraft(JSON.parse(raw));
      if (parsed) return parsed;
    }
  } catch {
    // 忽略 localStorage 不可用的情况。
  }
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

export function PopupApp() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const navigate = useNavigate();
  const location = useLocation();

  const [offline, setOffline] = useState(false);
  const [connectError, setConnectError] = useState("");
  const [activeEnvName, setActiveEnvName] = useState("");
  const [accessCode, setAccessCodeState] = useState("");
  const [info, setInfoState] = useState<CredentialInfo | null>(null);
  const [company, setCompanyState] = useState("");
  const [link, setLinkState] = useState("");
  const [category, setCategoryState] = useState<Category>("spring");
  const [busy, setBusy] = useState<PopupBusyKind>(null);

  const serverUrlRef = useRef(DEFAULT_SERVER);
  const accessCodeRef = useRef("");
  const ssoTokenRef = useRef("");
  const activeEnvIdRef = useRef("");
  const infoRef = useRef<CredentialInfo | null>(null);
  const companyRef = useRef("");
  const linkRef = useRef("");
  const categoryRef = useRef<Category>("spring");
  const serverYearRef = useRef<number | null>(null);
  const initializeRef = useRef(false);
  const companyInputRef = useRef<InputRef>(null);
  const linkInputRef = useRef<InputRef>(null);

  const setAccessCode = useCallback((value: string) => {
    accessCodeRef.current = value;
    setAccessCodeState(value);
  }, []);

  const setInfo = useCallback((value: CredentialInfo | null) => {
    infoRef.current = value;
    setInfoState(value);
  }, []);

  const setCompany = useCallback((value: string) => {
    companyRef.current = value;
    setCompanyState(value);
  }, []);

  const setLink = useCallback((value: string) => {
    linkRef.current = value;
    setLinkState(value);
  }, []);

  const setCategory = useCallback((value: Category) => {
    categoryRef.current = value;
    setCategoryState(value);
  }, []);

  const credential = useCallback(() => ssoTokenRef.current || accessCodeRef.current, []);

  const ensureTokenFresh = useCallback(async (token: string, force = false) => {
    if (!token || token.startsWith("rt_")) return token;
    const refreshed = await ensureFreshCredential({ force, token });
    if (refreshed.token !== ssoTokenRef.current) {
      ssoTokenRef.current = refreshed.token;
    }
    return refreshed.token;
  }, []);

  const persistDraft = useCallback(() => {
    const draft: EntryDraft = {
      company: companyRef.current,
      link: linkRef.current,
      category: categoryRef.current,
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
  }, []);

  const showToast = useCallback((content: string, isError = false) => {
    message.open({
      type: isError ? "error" : "success",
      content,
      duration: 2.6,
    });
  }, [message]);

  const showConnect = useCallback((errorMessage = "") => {
    setConnectError(errorMessage);
    navigate("/connect", { replace: true });
  }, [navigate]);

  const refreshClock = useCallback(async () => {
    const result = await fetchServerClock(serverUrlRef.current);
    setOffline(result.offline);
    if (result.year) {
      serverYearRef.current = result.year;
    }
    return result.year;
  }, []);

  const loadSettings = useCallback(async () => {
    const stored = await chrome.storage.local.get([
      SERVER_KEY,
      CODE_KEY,
      CATEGORY_KEY,
      ENVS_KEY,
      ACTIVE_ENV_KEY,
    ]);
    serverUrlRef.current = (stored[SERVER_KEY] as string) || DEFAULT_SERVER;
    const storedCode = (stored[CODE_KEY] as string) || "";
    setAccessCode(storedCode);
    const storedCredential = await readOAuthCredential();
    ssoTokenRef.current = storedCredential.token;

    const profiles = normalizeProfiles(stored[ENVS_KEY]);
    let activeId = (stored[ACTIVE_ENV_KEY] as string) || "";
    let list = profiles;
    if (profiles === null) {
      const { host, port } = parseServer(serverUrlRef.current);
      const env = { id: newEnvId(), name: t("options.defaultEnv"), host, port };
      activeId = env.id;
      list = [env];
      await chrome.storage.local.set({
        [ENVS_KEY]: [env],
        [ACTIVE_ENV_KEY]: env.id,
      });
    }
    const active = (list ?? []).find((env) => env.id === activeId);
    if (active) {
      activeEnvIdRef.current = active.id;
      setActiveEnvName(active.name);
      serverUrlRef.current = normalizeServer(active.host, active.port);
    } else {
      activeEnvIdRef.current = "";
      setActiveEnvName("");
    }
  }, [setAccessCode, t]);

  const fillFromQuery = useCallback(() => {
    const queryLink = PAGE_PARAMS.get("link");
    const title = PAGE_PARAMS.get("title");
    if (queryLink && !isAppUrl(queryLink, serverUrlRef.current)) {
      setLink(queryLink);
    }
    if (title && !isAppUrl(queryLink || "", serverUrlRef.current)) {
      setCompany(guessCompany(title));
    }
  }, [setCompany, setLink]);

  const requestWithRefresh = useCallback(async <T,>(
    path: string,
    options?: Parameters<typeof apiRequest>[3],
  ): Promise<ApiResult<T>> => {
    let current = credential();
    let result = await apiRequest<T>(serverUrlRef.current, current, path, options);
    if (result.status === 401 && current && !current.startsWith("rt_")) {
      try {
        const refreshed = await ensureTokenFresh(current, true);
        if (refreshed && refreshed !== current) {
          current = refreshed;
          result = await apiRequest<T>(serverUrlRef.current, current, path, options);
        }
      } catch {
        // 刷新网络失败时保留原结果，由调用方按现有错误提示处理。
      }
    }
    return result;
  }, [credential, ensureTokenFresh]);

  const loadDefaults = useCallback(async () => {
    try {
      const result = await requestWithRefresh<QuickEntryDefaults>("/system/quick-entry/defaults");
      if (result.ok && result.data) {
        const data = result.data;
        if (data.defaultCategory && CATEGORIES.includes(data.defaultCategory)) {
          setCategory(data.defaultCategory);
        }
        const year = serverYearFrom(data.serverTime);
        if (year) {
          serverYearRef.current = year;
        }
      }
    } catch {
      // 读取默认配置失败不影响手动录入。
    }
  }, [requestWithRefresh, setCategory]);

  const startEntry = useCallback(async () => {
    setConnectError("");
    navigate("/entry", { replace: true });
    await loadDefaults();
    const draft = await readStoredDraft();
    if (draft) {
      setCompany(draft.company);
      setLink(draft.link);
      setCategory(draft.category);
    }
  }, [loadDefaults, navigate, setCategory, setCompany, setLink]);

  const handleConnect = useCallback(async () => {
    setConnectError("");
    if (!activeEnvIdRef.current) {
      setConnectError(t("options.needEnv"));
      return;
    }
    const code = accessCodeRef.current.trim();
    if (!code) {
      setConnectError(t("common.msgCodeRequired"));
      return;
    }
    setBusy("connect");
    try {
      const result = await validateCode(serverUrlRef.current, code);
      setOffline(false);
      if (!result.data || !result.data.valid) {
        setConnectError(validateMessage(result, t));
        return;
      }
      if (result.data.scope !== "read" && result.data.scope !== "readwrite") {
        setConnectError(t("common.msgWriteOnlyConnect"));
        return;
      }
      setAccessCode(code);
      ssoTokenRef.current = "";
      setInfo(result.data);
      await clearCredential();
      await chrome.storage.local.set({
        [SERVER_KEY]: serverUrlRef.current,
        [CODE_KEY]: code,
      });
      await startEntry();
    } catch {
      setOffline(true);
      setConnectError(t("common.msgOffline"));
    } finally {
      setBusy(null);
    }
  }, [setAccessCode, setInfo, showConnect, startEntry, t]);

  const validateSsoWithOffline = useCallback(async (token: string) => {
    try {
      let activeToken = token;
      if (activeToken && !activeToken.startsWith("rt_")) {
        activeToken = await ensureTokenFresh(activeToken, false);
      }
      let result = activeToken
        ? await validateSsoCredential(serverUrlRef.current, activeToken)
        : invalidSsoResult();
      if (activeToken && isRefreshableSsoResult(result)) {
        const refreshed = await ensureTokenFresh(activeToken, true);
        if (refreshed && refreshed !== activeToken) {
          activeToken = refreshed;
          result = await validateSsoCredential(serverUrlRef.current, activeToken);
        } else if (!refreshed) {
          result = invalidSsoResult();
        }
      }
      setOffline(false);
      return result;
    } catch (error) {
      setOffline(true);
      throw error;
    }
  }, [ensureTokenFresh]);

  const handleSsoLogin = useCallback(async () => {
    setConnectError("");
    if (!activeEnvIdRef.current) {
      setConnectError(t("options.needEnv"));
      return;
    }
    setBusy("sso");
    try {
      // 已有本地 OAuth 凭证时先直接重试校验，避免重新走浏览器登录授权。
      if (ssoTokenRef.current) {
        const existing = await validateSsoWithOffline(ssoTokenRef.current);
        if (existing.data && existing.data.valid
            && (existing.data.scope === "read" || existing.data.scope === "readwrite")) {
          setInfo(existing.data);
          await startEntry();
          return;
        }
        if (existing.data && existing.data.valid) {
          setConnectError(t("common.msgWriteOnlyConnect"));
          return;
        }
        if (isTransientSsoResult(existing)) {
          setConnectError(t("common.msgSsoRetained"));
          return;
        }
      }
      const result = await oauthLogin(serverUrlRef.current);
      // 先持久化 OAuth 凭证再校验，校验失败也保留在本地供下次重试。
      ssoTokenRef.current = result.token;
      await saveCredential(result.token, serverUrlRef.current, result.refreshToken, result.expiresAt);
      const checked = await validateSsoWithOffline(result.token);
      if (!checked.data || !checked.data.valid) {
        setConnectError(`${validateSsoMessage(checked, t)} · ${t("common.msgSsoRetained")}`);
        return;
      }
      if (checked.data.scope !== "read" && checked.data.scope !== "readwrite") {
        setConnectError(t("common.msgWriteOnlyConnect"));
        return;
      }
      setAccessCode("");
      setInfo(checked.data);
      await saveCredential(ssoTokenRef.current || result.token, serverUrlRef.current);
      await chrome.storage.local.set({ [CODE_KEY]: "" });
      await startEntry();
    } catch (caught) {
      if (oauthErrorKey(caught) === "common.msgOAuthCancelled") {
        setConnectError(t("popup.ssoCancelled"));
        return;
      }
      const offlineFailure = isNetworkError(caught);
      if (offlineFailure) {
        setOffline(true);
      }
      const errorMessage = localizeOAuthError(caught, t);
      setConnectError(
        offlineFailure && ssoTokenRef.current
          ? `${errorMessage} · ${t("common.msgSsoRetained")}`
          : errorMessage,
      );
    } finally {
      setBusy(null);
    }
  }, [setAccessCode, setInfo, startEntry, t, validateSsoWithOffline]);

  const handleSubmit = useCallback(async () => {
    if (infoRef.current && infoRef.current.scope === "read") {
      showToast(t("popup.msgReadOnlySubmit"), true);
      return;
    }
    const companyValue = companyRef.current.trim();
    const linkValue = linkRef.current.trim();
    if (!companyValue || !linkValue) {
      showToast(t("popup.msgRequired"), true);
      return;
    }
    setBusy("submit");
    try {
      const current = credential();
      // 每次录入前重新校验：存在、未过期、用户可用、状态正常。
      const checked = current.startsWith("rt_")
        ? await validateCredential(serverUrlRef.current, current)
        : await validateSsoWithOffline(current);
      setOffline(false);
      if (!checked.data || !checked.data.valid) {
        const errorMessage = current.startsWith("rt_")
          ? validateMessage(checked, t)
          : validateSsoMessage(checked, t);
        showToast(errorMessage, true);
        showConnect(errorMessage);
        return;
      }
      if (checked.data.scope === "read") {
        showToast(t("popup.msgReadOnlySubmit"), true);
        return;
      }
      setInfo(checked.data);
      // 年度以服务器时间为准；提交前重新获取，避免本机时钟偏差或跨年时归错年度。
      await refreshClock();
      if (!serverYearRef.current) {
        setOffline(true);
        showToast(t("common.msgOffline"), true);
        return;
      }
      const payload = {
        companyName: companyValue,
        link: linkValue,
        category: categoryRef.current,
        status: "screening",
        year: serverYearRef.current,
      };
      const result = await requestWithRefresh("/applications", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      if (!result.ok) {
        if (result.status === 401) {
          const errorMessage = t("popup.msgRevalidate");
          showToast(errorMessage, true);
          showConnect(errorMessage);
        } else if (result.status === 429) {
          showToast(t("common.msgRateLimited"), true);
        } else {
          showToast(t("popup.msgSubmitFailed"), true);
        }
        return;
      }
      showToast(t("popup.msgJoined"));
      setCompany("");
      setLink("");
      persistDraft();
      companyInputRef.current?.focus();
    } catch {
      setOffline(true);
      showToast(t("common.msgOffline"), true);
    } finally {
      setBusy(null);
    }
  }, [credential, persistDraft, refreshClock, requestWithRefresh, setCompany, setInfo, setLink, showConnect, showToast, t, validateSsoWithOffline]);

  const updateCompany = useCallback((value: string) => {
    setCompany(value);
    persistDraft();
  }, [persistDraft, setCompany]);

  const updateLink = useCallback((value: string) => {
    setLink(value);
    persistDraft();
  }, [persistDraft, setLink]);

  const selectCategory = useCallback((value: Category) => {
    setCategory(value);
    persistDraft();
  }, [persistDraft, setCategory]);

  const handleClear = useCallback(() => {
    setCompany("");
    setLink("");
    persistDraft();
    companyInputRef.current?.focus();
  }, [persistDraft, setCompany, setLink]);

  const init = useCallback(async () => {
    try {
      await loadSettings();
      fillFromQuery();
    } catch {
      fillFromQuery();
      setOffline(true);
      showConnect(t("common.msgOffline"));
      return;
    }

    const current = credential();
    if (!current) {
      showConnect("");
      // 打开弹窗时先探测服务器，无法连接时明确提示，而不是留下空白内容。
      if (activeEnvIdRef.current) {
        await refreshClock();
      }
      return;
    }
    try {
      const result = current.startsWith("rt_")
        ? await validateCredential(serverUrlRef.current, current)
        : await validateSsoWithOffline(current);
      setOffline(false);
      if (result.data && result.data.valid
          && (result.data.scope === "read" || result.data.scope === "readwrite")) {
        setInfo(result.data);
        await startEntry();
        return;
      }
      if (current.startsWith("rt_")) {
        showConnect(validateMessage(result, t));
      } else {
        const retained = isTransientSsoResult(result) ? ` · ${t("common.msgSsoRetained")}` : "";
        showConnect(validateSsoMessage(result, t) + retained);
      }
    } catch {
      setOffline(true);
      const retained = current.startsWith("rt_") ? "" : ` · ${t("common.msgSsoRetained")}`;
      showConnect(t("common.msgOffline") + retained);
    }
  }, [credential, fillFromQuery, loadSettings, refreshClock, setInfo, showConnect, startEntry, t, validateSsoWithOffline]);

  useEffect(() => {
    if (initializeRef.current) return;
    initializeRef.current = true;
    void init();
  }, [init]);

  useEffect(() => {
    const listener = (messagePayload: { type?: string } | undefined) => {
      if (!messagePayload || messagePayload.type !== "jobtrack:oauth-logged-out") return;
      ssoTokenRef.current = "";
      setInfo(null);
      void clearCredential();
      showConnect(t("options.ssoCleared"));
    };
    chrome.runtime.onMessage.addListener(listener);
    return () => chrome.runtime.onMessage.removeListener(listener);
  }, [setInfo, showConnect, t]);

  useEffect(() => {
    if (!IS_EMBEDDED) return;
    const root = document.getElementById("root");
    if (!root) return;
    const notify = () => {
      // 不能测量 body：部分全局样式会把 body 高度设为 100% 视口，
      // 与 iframe 高度互相影响会导致面板不断收缩。
      const height = Math.ceil(root.getBoundingClientRect().height);
      window.parent.postMessage({ type: "jobtrack:panel-height", height }, "*");
    };
    const observer = new ResizeObserver(notify);
    observer.observe(root);
    window.addEventListener("resize", notify);
    window.addEventListener("load", notify);
    notify();
    return () => {
      observer.disconnect();
      window.removeEventListener("resize", notify);
      window.removeEventListener("load", notify);
    };
  }, []);

  const handleClose = () => {
    if (location.pathname === "/entry") {
      persistDraft();
    }
    if (IS_EMBEDDED) {
      window.parent.postMessage({ type: "jobtrack:close-panel" }, "*");
      return;
    }
    window.close();
  };

  const contextValue: PopupContextValue = {
    offline,
    connectError,
    activeEnvName,
    serverUrl: serverUrlRef.current,
    accessCode,
    info,
    company,
    link,
    category,
    busy,
    setAccessCode,
    updateCompany,
    updateLink,
    selectCategory,
    handleConnect,
    handleSsoLogin,
    handleClear,
    handleSubmit,
    openConnect: () => showConnect(""),
    companyInputRef,
    linkInputRef,
  };

  return (
    <PopupContext.Provider value={contextValue}>
      <header className="popup-head">
        <div className="head-title">
          <img className="head-logo" src="/icon32.png" alt="ResumeTrail" />
          <strong>{t("popup.title")}</strong>
        </div>
        <div className="head-actions">
          <Button
            className="icon-button"
            type="text"
            size="small"
            icon={<SettingOutlined />}
            title={t("common.settings")}
            aria-label={t("common.settings")}
            onClick={() => chrome.runtime.openOptionsPage()}
          />
          <Button
            className="icon-button"
            type="text"
            size="small"
            icon={<CloseOutlined />}
            title={t("common.close")}
            aria-label={t("common.close")}
            onClick={handleClose}
          />
        </div>
      </header>

      <main className="popup-body">
        {offline ? (
          <Alert className="offline-banner" type="error" showIcon message={t("common.msgOffline")} />
        ) : null}
        <Routes>
          <Route path="/connect" element={<ConnectView />} />
          <Route path="/entry" element={<EntryView />} />
          <Route
            path="*"
            element={(
              <div className="loading-view">
                <Spin size="small" />
              </div>
            )}
          />
        </Routes>
      </main>
    </PopupContext.Provider>
  );
}
