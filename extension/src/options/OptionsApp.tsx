import { useCallback, useEffect, useRef, useState } from "react";
import {
  Alert,
  App as AntdApp,
  Avatar,
  Button,
  Card,
  Form,
  Input,
  Segmented,
  Select,
  Table,
  Tag,
  Tooltip,
  type InputRef,
  type TableColumnsType,
} from "antd";
import {
  CheckOutlined,
  CloseOutlined,
  DeleteOutlined,
  PlusOutlined,
} from "@ant-design/icons";
import { LOCALE_LABELS, useDocumentTitle, useI18n } from "../i18n";
import {
  invalidSsoResult,
  isRefreshableSsoResult,
  isTransientSsoResult,
  testServer,
  validateCode,
  validateKey,
  validateSsoCredential,
  validateSsoKey,
} from "../shared/api";
import { oauthErrorKey } from "../shared/errors";
import {
  ACTIVE_ENV_KEY,
  CODE_KEY,
  DEFAULT_PORT,
  DEFAULT_SERVER,
  ENVS_KEY,
  SERVER_KEY,
} from "../shared/constants";
import {
  clearCredential,
  ensureFreshCredential,
  login as oauthLogin,
  logout as oauthLogout,
  readCredential as readOAuthCredential,
  saveCredential,
} from "../shared/oauth";
import type {
  ApiResult,
  CredentialInfo,
  EnvStatus,
  ServerProfile,
  Translator,
} from "../shared/types";
import {
  newEnvId,
  normalizeHost,
  normalizeProfiles,
  normalizeServer,
  parsePortValue,
  parseServer,
  resolveAssetUrl,
  scopeLabel,
} from "../shared/utils";

const ENV_STATUS_KEYS: Record<EnvStatus, string> = {
  idle: "options.envStatusIdle",
  testing: "options.envStatusTesting",
  ok: "options.envStatusOk",
  fail: "options.envStatusFail",
};

type MessageRenderer = (t: Translator) => string;

interface StatusState {
  render: MessageRenderer | null;
  tone: "idle" | "ok" | "fail";
}

interface ConnectErrorState {
  render: MessageRenderer;
}

interface EnvFormValues {
  name?: string;
  host?: string;
  port?: string;
}

const RESOURCE_KEYS: Record<string, string> = {
  dashboard: "options.ssoResourceDashboard",
  applications: "options.ssoResourceApplications",
  resumes: "options.ssoResourceResumes",
  job_fairs: "options.ssoResourceJobFairs",
  shares: "options.ssoResourceShares",
  statistics: "options.ssoResourceStatistics",
  trash: "options.ssoResourceTrash",
  profile: "options.ssoResourceProfile",
};

function resourceLabels(resources: string[] | undefined, t: Translator): string {
  const list = Array.isArray(resources) ? resources : [];
  const labels = list.map((item) => (RESOURCE_KEYS[item] ? t(RESOURCE_KEYS[item]) : item));
  return labels.length ? labels.join("、") : "—";
}

function maskToken(token: string): string {
  if (!token) return "";
  if (token.length <= 24) return token;
  return `${token.slice(0, 12)}...${token.slice(-8)}`;
}

type AuthMode = "sso" | "code";

export function OptionsApp() {
  const { t, locale, setLocale, supported } = useI18n();
  const { message } = AntdApp.useApp();
  useDocumentTitle("options.pageTitle");

  const [serverUrl, setServerUrl] = useState(DEFAULT_SERVER);
  const [accessCode, setAccessCode] = useState("");
  const [ssoToken, setSsoToken] = useState("");
  const [ssoInfo, setSsoInfo] = useState<CredentialInfo | null>(null);
  const [environments, setEnvironments] = useState<ServerProfile[]>([]);
  const [activeEnvId, setActiveEnvId] = useState("");
  const [envStatus, setEnvStatus] = useState<Record<string, EnvStatus>>({});
  // 注意：不要把函数本身直接传给 setState，否则 React 会把它当成更新函数执行；
  // 这里用对象包裹文案渲染函数，服务器离线时设置页也能正常展示错误提示。
  const [connectError, setConnectError] = useState<ConnectErrorState | null>(null);
  const [status, setStatus] = useState<StatusState>({ render: null, tone: "idle" });
  const [authMode, setAuthMode] = useState<AuthMode>("sso");
  const [showEnvForm, setShowEnvForm] = useState(false);
  const [ssoLoading, setSsoLoading] = useState(false);
  const [logoutLoading, setLogoutLoading] = useState(false);
  const [connectLoading, setConnectLoading] = useState(false);

  const serverUrlRef = useRef(DEFAULT_SERVER);
  const accessCodeRef = useRef("");
  const ssoTokenRef = useRef("");
  const ssoFailureRef = useRef<{ status: number; reason: string; transient: boolean } | null>(null);
  const environmentsRef = useRef<ServerProfile[]>([]);
  const activeEnvIdRef = useRef("");
  const envStatusRef = useRef<Record<string, EnvStatus>>({});
  const connectErrorRef = useRef<MessageRenderer | null>(null);
  const statusRenderRef = useRef<MessageRenderer | null>(null);
  const initializedRef = useRef(false);
  const envNameRef = useRef<InputRef>(null);
  const [envForm] = Form.useForm<EnvFormValues>();

  const updateServerUrl = useCallback((value: string) => {
    serverUrlRef.current = value;
    setServerUrl(value);
  }, []);

  const updateAccessCode = useCallback((value: string) => {
    accessCodeRef.current = value;
    setAccessCode(value);
  }, []);

  const updateSsoToken = useCallback((value: string) => {
    ssoTokenRef.current = value;
    setSsoToken(value);
  }, []);

  const updateSsoInfo = useCallback((value: CredentialInfo | null) => {
    setSsoInfo(value);
  }, []);

  const updateEnvironments = useCallback((value: ServerProfile[]) => {
    environmentsRef.current = value;
    setEnvironments(value);
  }, []);

  const updateActiveEnvId = useCallback((value: string) => {
    activeEnvIdRef.current = value;
    setActiveEnvId(value);
  }, []);

  const updateEnvStatus = useCallback((id: string, value: EnvStatus) => {
    const next = { ...envStatusRef.current, [id]: value };
    envStatusRef.current = next;
    setEnvStatus(next);
  }, []);

  const updateConnectError = useCallback((render: MessageRenderer | null) => {
    connectErrorRef.current = render;
    setConnectError(render ? { render } : null);
  }, []);

  const updateStatus = useCallback((render: MessageRenderer, ok: boolean) => {
    statusRenderRef.current = render;
    setStatus({ render, tone: ok ? "ok" : "fail" });
  }, []);

  const appendStatus = useCallback((suffixKey: string) => {
    const previous = statusRenderRef.current;
    updateStatus((t) => {
      const base = previous ? previous(t) : t("options.statusUntested");
      return `${base} · ${t(suffixKey)}`;
    }, true);
  }, [updateStatus]);

  const persistEnvs = useCallback(async () => {
    await chrome.storage.local.set({
      [ENVS_KEY]: environmentsRef.current,
      [ACTIVE_ENV_KEY]: activeEnvIdRef.current,
    });
  }, []);

  const ensureTokenFresh = useCallback(async (token: string, force = false) => {
    if (!token || token.startsWith("rt_")) return token;
    const credential = await ensureFreshCredential({ force, token });
    if (credential.token !== ssoTokenRef.current) {
      updateSsoToken(credential.token);
    }
    return credential.token;
  }, [updateSsoToken]);

  const validateSso = useCallback(async (
    token: string,
    silent = false,
  ): Promise<CredentialInfo | null> => {
    ssoFailureRef.current = null;
    try {
      let activeToken = token;
      if (activeToken && !activeToken.startsWith("rt_")) {
        activeToken = await ensureTokenFresh(activeToken, false);
      }
      let result: ApiResult<CredentialInfo> = activeToken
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
      const data = result.data;
      if (!data || !data.valid) {
        const reason = data?.reason;
        const messageKey = validateSsoKey(result);
        const transient = isTransientSsoResult(result);
        ssoFailureRef.current = {
          status: result.status,
          reason: reason || "",
          transient,
        };
        updateSsoInfo(null);
        if (!silent) {
          const render: MessageRenderer = (t) => {
            const base = t(messageKey);
            return transient ? `${base} · ${t("common.msgSsoRetained")}` : base;
          };
          updateConnectError(render);
          updateStatus(render, false);
        }
        return null;
      }
      updateConnectError(null);
      ssoFailureRef.current = null;
      updateSsoInfo(data);
      const account = data.displayName || data.username || "";
      const expiresOn = data.expiresOn;
      updateStatus((t) => {
        const line = t("options.msgSsoConnectedLine", { account });
        return line + (expiresOn ? t("options.msgExpiresOn", { date: expiresOn }) : "");
      }, true);
      return data;
    } catch {
      ssoFailureRef.current = { status: 0, reason: "network", transient: true };
      updateSsoInfo(null);
      if (!silent) {
        const render: MessageRenderer = (t) => (
          `${t("common.msgOffline")} · ${t("common.msgSsoRetained")}`
        );
        updateConnectError(render);
        updateStatus(render, false);
      }
      return null;
    }
  }, [ensureTokenFresh, updateConnectError, updateSsoInfo, updateStatus]);

  const validate = useCallback(async (silent = false): Promise<boolean> => {
    const code = accessCodeRef.current.trim();
    if (!code) {
      updateStatus((t) => t("common.msgCodeRequired"), false);
      return false;
    }
    try {
      const result = await validateCode(serverUrlRef.current, code);
      const data = result.data;
      if (!result.ok || !data || !data.valid) {
        const messageKey = validateKey(result);
        if (!silent) {
          const render: MessageRenderer = (t) => t(messageKey);
          updateConnectError(render);
          updateStatus(render, false);
        }
        return false;
      }
      if (data.scope !== "read" && data.scope !== "readwrite") {
        updateConnectError((t) => t("common.msgWriteOnlyConnect"));
        updateStatus((t) => t("options.msgOnlyWriteInvalid"), false);
        return false;
      }
      updateConnectError(null);
      const account = data.displayName || data.username || "";
      const scope = data.scope;
      const expiresOn = data.expiresOn;
      updateStatus((t) => {
        const line = t("options.msgConnectedLine", {
          account,
          scope: scopeLabel(scope, t),
        });
        const expiry = expiresOn
          ? t("options.msgExpiresOn", { date: expiresOn })
          : t("options.msgLongTerm");
        return line + expiry;
      }, true);
      return true;
    } catch {
      if (!silent) {
        updateConnectError((t) => t("common.msgOffline"));
      }
      updateStatus((t) => t("common.msgOffline"), false);
      return false;
    }
  }, [updateConnectError, updateStatus]);

  const load = useCallback(async () => {
    const stored = await chrome.storage.local.get([
      SERVER_KEY,
      CODE_KEY,
      ENVS_KEY,
      ACTIVE_ENV_KEY,
    ]);
    const storedServer = (stored[SERVER_KEY] as string) || DEFAULT_SERVER;
    updateServerUrl(storedServer);
    const storedCode = (stored[CODE_KEY] as string) || "";
    updateAccessCode(storedCode);
    const credential = await readOAuthCredential();
    updateSsoToken(credential.token);
    setAuthMode(!credential.token && storedCode ? "code" : "sso");

    const profiles = normalizeProfiles(stored[ENVS_KEY]);
    if (profiles === null) {
      const { host, port } = parseServer(storedServer);
      const env: ServerProfile = {
        id: newEnvId(),
        name: t("options.defaultEnv"),
        host,
        port: port || DEFAULT_PORT,
      };
      updateEnvironments([env]);
      updateActiveEnvId(env.id);
      await persistEnvs();
    } else {
      updateEnvironments(profiles);
      const storedActive = (stored[ACTIVE_ENV_KEY] as string) || "";
      updateActiveEnvId(profiles.some((env) => env.id === storedActive) ? storedActive : "");
    }

    const active = environmentsRef.current.find((env) => env.id === activeEnvIdRef.current);
    if (active) {
      const url = normalizeServer(active.host, active.port);
      updateServerUrl(url);
      await chrome.storage.local.set({ [SERVER_KEY]: url });
    }

    if (ssoTokenRef.current) {
      const data = await validateSso(ssoTokenRef.current, false);
      if (activeEnvIdRef.current) {
        updateEnvStatus(activeEnvIdRef.current, data ? "ok" : "fail");
      }
    } else if (accessCodeRef.current) {
      const ok = await validate(true);
      if (activeEnvIdRef.current) {
        updateEnvStatus(activeEnvIdRef.current, ok ? "ok" : "fail");
      }
    }
  }, [
    persistEnvs,
    t,
    updateAccessCode,
    updateActiveEnvId,
    updateEnvStatus,
    updateEnvironments,
    updateServerUrl,
    updateSsoToken,
    validate,
    validateSso,
  ]);

  useEffect(() => {
    if (initializedRef.current) return;
    initializedRef.current = true;
    void load();
  }, [load]);

  useEffect(() => {
    const listener = (messagePayload: { type?: string } | undefined) => {
      if (!messagePayload || messagePayload.type !== "jobtrack:oauth-logged-out") return;
      updateSsoToken("");
      updateSsoInfo(null);
      void clearCredential();
      updateConnectError(null);
      updateStatus((t) => t("options.ssoCleared"), false);
    };
    chrome.runtime.onMessage.addListener(listener);
    return () => chrome.runtime.onMessage.removeListener(listener);
  }, [updateConnectError, updateStatus, updateSsoInfo, updateSsoToken]);

  const startSsoLogin = async () => {
    updateConnectError(null);
    const env = environmentsRef.current.find((item) => item.id === activeEnvIdRef.current);
    if (!env) {
      updateConnectError((t) => t("options.needEnv"));
      return;
    }
    const url = normalizeServer(env.host, env.port);
    updateServerUrl(url);
    setAuthMode("sso");
    setSsoLoading(true);
    updateStatus((t) => t("options.ssoLoggingIn"), true);
    try {
      // 已有本地 OAuth 凭证时先直接重试校验，避免让用户重新登录授权。
      if (ssoTokenRef.current) {
        const existing = await validateSso(ssoTokenRef.current, false);
        if (existing) {
          updateEnvStatus(env.id, "ok");
          appendStatus("options.ssoLoginSuccess");
          return;
        }
        if (ssoFailureRef.current && ssoFailureRef.current.transient) {
          updateConnectError((t) => t("common.msgSsoRetained"));
          return;
        }
      }
      const result = await oauthLogin(url);
      // 先保存 OAuth 凭证，再校验；校验失败也保留，下次可直接重试。
      updateSsoToken(result.token);
      await saveCredential(result.token, url, result.refreshToken, result.expiresAt);
      const data = await validateSso(result.token, false);
      if (!data) {
        const previous = connectErrorRef.current;
        updateConnectError((t) => {
          const retained = t("common.msgSsoRetained");
          const base = previous ? previous(t) : "";
          if (!base) return retained;
          return base.includes(retained) ? base : `${base} · ${retained}`;
        });
        return;
      }
      updateAccessCode("");
      await saveCredential(ssoTokenRef.current || result.token, url);
      await chrome.storage.local.set({
        [CODE_KEY]: "",
        [ACTIVE_ENV_KEY]: activeEnvIdRef.current,
      });
      updateEnvStatus(env.id, "ok");
      appendStatus("options.ssoLoginSuccess");
    } catch (error) {
      const errorKey = oauthErrorKey(error);
      if (errorKey === "common.msgOAuthCancelled") {
        updateStatus((t) => t("options.ssoCancelled"), false);
        return;
      }
      updateConnectError((t) => t(errorKey));
      updateStatus((t) => t(errorKey), false);
    } finally {
      setSsoLoading(false);
    }
  };

  const reloginWithLocalToken = async () => {
    updateConnectError(null);
    const token = ssoTokenRef.current.trim();
    if (!token) {
      updateConnectError((t) => t("common.msgSsoInvalid"));
      return;
    }
    const env = environmentsRef.current.find((item) => item.id === activeEnvIdRef.current);
    if (!env) {
      updateConnectError((t) => t("options.needEnv"));
      return;
    }
    const url = normalizeServer(env.host, env.port);
    updateServerUrl(url);
    setAuthMode("sso");
    setSsoLoading(true);
    updateStatus((t) => t("options.ssoReloggingIn"), true);
    try {
      // 直接携带本地已保存的 OAuth2.1 JWT 去服务端校验并重新登录，不发起新的授权流程。
      const data = await validateSso(token, false);
      if (!data) {
        const renderer = connectErrorRef.current;
        message.error(renderer ? renderer(t) : t("common.msgSsoInvalid"));
        return;
      }
      await saveCredential(ssoTokenRef.current || token, url);
      updateEnvStatus(env.id, "ok");
      appendStatus("options.ssoLoginSuccess");
      message.success(t("options.ssoLoginSuccess"));
    } finally {
      setSsoLoading(false);
    }
  };

  const deleteLocalCredential = async () => {
    updateSsoToken("");
    updateSsoInfo(null);
    await clearCredential();
    updateConnectError(null);
    updateStatus((t) => t("options.ssoCleared"), false);
  };

  const handleSave = async () => {
    updateConnectError(null);
    const env = environmentsRef.current.find((item) => item.id === activeEnvIdRef.current);
    if (!env) {
      updateConnectError((t) => t("options.needEnv"));
      return;
    }
    const url = normalizeServer(env.host, env.port);
    updateServerUrl(url);
    const code = accessCodeRef.current.trim();
    updateAccessCode(code);
    setConnectLoading(true);
    try {
      const ok = await validate(false);
      if (!ok) {
        return;
      }
      updateSsoToken("");
      updateSsoInfo(null);
      await clearCredential();
      await chrome.storage.local.set({
        [SERVER_KEY]: url,
        [CODE_KEY]: code,
        [ACTIVE_ENV_KEY]: activeEnvIdRef.current,
      });
      updateEnvStatus(env.id, "ok");
      appendStatus("common.saved");
    } finally {
      setConnectLoading(false);
    }
  };

  const handleSsoClear = async () => {
    let token = ssoTokenRef.current;
    const url = serverUrlRef.current;
    setLogoutLoading(true);
    let result: { ok: boolean; status: number } | null = null;
    try {
      if (token && !token.startsWith("rt_")) {
        try {
          token = await ensureTokenFresh(token, false) || token;
        } catch {
          // 刷新失败时仍尝试用现有令牌退出，本地凭证随后清理。
        }
      }
      if (token) {
        result = await oauthLogout(url, token);
        if (result.status === 401 && !token.startsWith("rt_")) {
          try {
            const refreshed = await ensureTokenFresh(token, true);
            if (refreshed && refreshed !== token) {
              result = await oauthLogout(url, refreshed);
            }
          } catch {
            // 忽略刷新失败，按原结果处理本地清理。
          }
        }
      }
    } finally {
      updateSsoToken("");
      updateSsoInfo(null);
      await clearCredential();
      const cleared = !result || result.ok || result.status === 401;
      const messageKey = cleared ? "options.ssoCleared" : "options.ssoLogoutFailed";
      updateConnectError(null);
      updateStatus((t) => t(messageKey), cleared);
      setLogoutLoading(false);
    }
  };

  const testEnv = async (id: string) => {
    const env = environmentsRef.current.find((item) => item.id === id);
    if (!env) return;
    updateEnvStatus(id, "testing");
    const ok = await testServer(env.host, env.port);
    if (!environmentsRef.current.some((item) => item.id === id)) return;
    updateEnvStatus(id, ok ? "ok" : "fail");
  };

  const useEnv = async (id: string) => {
    const env = environmentsRef.current.find((item) => item.id === id);
    if (!env) return;

    updateActiveEnvId(env.id);
    const url = normalizeServer(env.host, env.port);
    updateServerUrl(url);
    updateConnectError(null);
    updateEnvStatus(env.id, "testing");
    await persistEnvs();
    try {
      await chrome.storage.local.set({ [SERVER_KEY]: url });
    } catch {
      // 忽略存储异常，继续测试连接。
    }

    const ok = await testServer(env.host, env.port);
    if (!environmentsRef.current.some((item) => item.id === id)) return;
    const envName = env.name;
    if (!ok) {
      updateEnvStatus(id, "fail");
      updateStatus((t) => t("options.msgSwitchedFail", { name: envName }), false);
      return;
    }
    updateEnvStatus(id, "ok");
    if (ssoTokenRef.current) {
      const data = await validateSso(ssoTokenRef.current, true);
      updateEnvStatus(env.id, data ? "ok" : "fail");
    } else if (accessCodeRef.current) {
      await validate(true);
    } else {
      updateStatus((t) => t("options.msgSwitchedOk", { name: envName }), true);
    }
  };

  const deleteEnv = async (id: string) => {
    const wasActive = activeEnvIdRef.current === id;
    const next = environmentsRef.current.filter((env) => env.id !== id);
    updateEnvironments(next);
    const nextStatus = { ...envStatusRef.current };
    delete nextStatus[id];
    envStatusRef.current = nextStatus;
    setEnvStatus(nextStatus);
    if (wasActive) {
      const nextEnv = next[0];
      updateActiveEnvId(nextEnv ? nextEnv.id : "");
      if (nextEnv) {
        const url = normalizeServer(nextEnv.host, nextEnv.port);
        updateServerUrl(url);
        await chrome.storage.local.set({ [SERVER_KEY]: url });
      }
    }
    await persistEnvs();
  };

  const openEnvForm = () => {
    const active = environmentsRef.current.find((env) => env.id === activeEnvIdRef.current);
    const current = envForm.getFieldsValue();
    setShowEnvForm(true);
    window.setTimeout(() => {
      envForm.setFieldsValue({
        name: "",
        host: current.host || (active ? active.host : ""),
        port: current.port || (active ? active.port : ""),
      });
      envNameRef.current?.focus();
    }, 30);
  };

  const closeEnvForm = () => {
    envForm.resetFields();
    setShowEnvForm(false);
  };

  const addEnv = async (values: EnvFormValues) => {
    const name = String(values.name || "").trim();
    const host = normalizeHost(String(values.host || ""));
    const port = parsePortValue(values.port);
    const env: ServerProfile = {
      id: newEnvId(),
      name,
      host,
      port,
    };
    updateEnvironments([...environmentsRef.current, env]);
    updateEnvStatus(env.id, "idle");
    await persistEnvs();
    envForm.resetFields();
    setShowEnvForm(false);
  };

  const handleClearCode = async () => {
    updateAccessCode("");
    await chrome.storage.local.set({ [CODE_KEY]: "" });
    updateConnectError(null);
    updateStatus((t) => t("options.msgCleared"), false);
  };

  const connected = Boolean(ssoToken && ssoInfo);
  const activeEnv = environments.find((env) => env.id === activeEnvId);
  const statusText = status.render ? status.render(t) : t("options.statusUntested");
  const connectErrorText = connectError ? connectError.render(t) : "";

  const columns: TableColumnsType<ServerProfile> = [
    {
      title: t("options.envName"),
      dataIndex: "name",
      ellipsis: true,
      render: (name: string) => <span className="env-name">{name}</span>,
    },
    {
      title: t("options.envHost"),
      dataIndex: "host",
      ellipsis: true,
      render: (host: string) => <span className="env-host" title={host}>{host}</span>,
    },
    {
      title: t("options.envPort"),
      dataIndex: "port",
      width: 76,
      render: (port: string) => <span className="env-port">{port}</span>,
    },
    {
      title: t("options.envStatus"),
      key: "status",
      width: 132,
      render: (_: unknown, env) => {
        const value = envStatus[env.id] || "idle";
        return (
          <span className={`env-status is-${value}`}>
            <span className="dot" />
            <span>{t(ENV_STATUS_KEYS[value] || ENV_STATUS_KEYS.idle)}</span>
          </span>
        );
      },
    },
    {
      key: "remove",
      width: 36,
      render: (_: unknown, env) => (
        <Tooltip title={t("options.envDeleteTitle")}>
          <Button
            type="text"
            size="small"
            danger
            className="env-remove"
            icon={<CloseOutlined />}
            aria-label={`${t("options.envDeleteTitle")} ${env.name}`}
            onClick={(event) => {
              event.stopPropagation();
              void deleteEnv(env.id);
            }}
          />
        </Tooltip>
      ),
    },
    {
      key: "use",
      width: 36,
      render: (_: unknown, env) => {
        const used = env.id === activeEnvId;
        const title = used ? t("options.envCheckUsedTitle") : t("options.envCheckUseTitle");
        return (
          <Tooltip title={title}>
            <Button
              type="text"
              size="small"
              className={`env-check${used ? " is-active" : ""}`}
              icon={<CheckOutlined />}
              aria-label={title}
              onClick={(event) => {
                event.stopPropagation();
                void useEnv(env.id);
              }}
            />
          </Tooltip>
        );
      },
    },
  ];

  const ssoDisplayName = ssoInfo?.displayName || ssoInfo?.username || "—";
  const ssoInitial = ssoDisplayName !== "—" ? Array.from(String(ssoDisplayName))[0] : "?";
  const ssoAvatarSrc = resolveAssetUrl(serverUrl, ssoInfo?.avatarUrl);

  return (
    <div className="options-page">
      <header className="popup-head options-head">
        <div className="brand">
          <img className="brand-image" src="/brand-logo.svg" alt="履途 ResumeTrail" />
        </div>
      </header>

      <main className="popup-body">
        <Card className="options-card" title={t("options.serviceTitle")}>
          <div className="current-env-field">
            <span>{t("options.currentEnv")}</span>
            <div className={`current-env-display${activeEnv ? " has-env" : ""}`}>
              <span className="dot" />
              <strong>{activeEnv ? activeEnv.name : t("options.currentEnvPlaceholder")}</strong>
            </div>
          </div>

          {connected && ssoInfo ? (
            <div className="sso-info">
              <div className="sso-info-head">
                <Avatar className="sso-info-avatar" size={38} src={ssoAvatarSrc || undefined}>
                  {ssoInitial}
                </Avatar>
                <div className="sso-info-user">
                  <strong>{ssoDisplayName}</strong>
                  <span>{ssoInfo.username ? `@${ssoInfo.username}` : ""}</span>
                </div>
                <Tag className="sso-info-badge">OAUTH2.1</Tag>
              </div>
              <div className="sso-info-grid">
                <div className="sso-info-item">
                  <span>{t("options.ssoInfoMethod")}</span>
                  <strong>{t("options.ssoInfoMethodValue")}</strong>
                </div>
                <div className="sso-info-item">
                  <span>{t("options.ssoInfoStatus")}</span>
                  <strong className="sso-info-ok">{t("options.ssoInfoConnected")}</strong>
                </div>
                <div className="sso-info-item">
                  <span>{t("options.ssoInfoExpires")}</span>
                  <strong>{ssoInfo.expiresOn || t("options.ssoInfoNever")}</strong>
                </div>
                <div className="sso-info-item">
                  <span>{t("options.ssoInfoResources")}</span>
                  <strong>{resourceLabels(ssoInfo.resources, t)}</strong>
                </div>
              </div>
              <Button
                type="link"
                className="link-button"
                loading={logoutLoading}
                onClick={() => void handleSsoClear()}
              >
                {logoutLoading ? t("options.ssoLoggingOut") : t("options.ssoLogout")}
              </Button>
            </div>
          ) : (
            <>
              <Segmented
                className="auth-segmented"
                block
                value={authMode}
                onChange={(value) => setAuthMode(value as AuthMode)}
                options={[
                  { label: t("options.ssoLogin"), value: "sso" },
                  { label: t("common.accessCode"), value: "code" },
                ]}
              />
              {authMode === "sso" ? (
                <div className="sso-panel">
                  <Button
                    className="primary sso-button"
                    type="primary"
                    loading={ssoLoading}
                    onClick={() => void startSsoLogin()}
                  >
                    <span className="sso-badge">OAUTH2.1</span>
                    <span>{ssoLoading ? t("options.ssoLoggingIn") : t("options.ssoLogin")}</span>
                  </Button>
                  <p className="sso-hint">{t("options.ssoHint")}</p>
                </div>
              ) : (
                <form
                  className="form auth-code-form"
                  onSubmit={(event) => {
                    event.preventDefault();
                    void handleSave();
                  }}
                >
                  <label>
                    <span>{t("common.accessCode")}</span>
                    <Input
                      value={accessCode}
                      placeholder="rt_..."
                      autoComplete="off"
                      onChange={(event) => updateAccessCode(event.target.value)}
                    />
                  </label>
                  <Button
                    className="primary"
                    type="primary"
                    htmlType="submit"
                    loading={connectLoading}
                  >
                    {t("common.saveAndVerify")}
                  </Button>
                </form>
              )}
            </>
          )}

          {connectErrorText ? (
            <Alert className="error" type="error" showIcon message={connectErrorText} />
          ) : null}
          <div className={`status-line tone-${status.tone}`}>
            <span className="dot" />
            <span>{statusText}</span>
          </div>

          {ssoToken ? (
            <div className="local-credential">
              <Avatar className="local-credential-avatar" size={32} src={ssoAvatarSrc || undefined}>
                {ssoInitial}
              </Avatar>
              <div className="local-credential-main">
                {ssoInfo && (ssoInfo.displayName || ssoInfo.username) ? (
                  <span className="local-credential-account">
                    {ssoInfo.displayName
                      ? `${ssoInfo.displayName}${ssoInfo.username ? ` · @${ssoInfo.username}` : ""}`
                      : `@${ssoInfo.username}`}
                  </span>
                ) : null}
                <code className="local-credential-token" title={ssoToken}>
                  {maskToken(ssoToken)}
                </code>
              </div>
              <div className="local-credential-actions">
                <Button
                  className="ghost relogin-button"
                  loading={ssoLoading}
                  onClick={() => void reloginWithLocalToken()}
                >
                  {t("options.relogin")}
                </Button>
                <Tooltip title={t("options.deleteCredential")}>
                  <Button
                    className="ghost delete-credential-button"
                    danger
                    icon={<DeleteOutlined />}
                    aria-label={t("options.deleteCredential")}
                    onClick={() => void deleteLocalCredential()}
                  />
                </Tooltip>
              </div>
            </div>
          ) : null}

          <div className="env-block">
            <div className="env-head">
              <span className="env-title">{t("options.envList")}</span>
              {!showEnvForm ? (
                <Button
                  className="mini-button"
                  size="small"
                  icon={<PlusOutlined />}
                  onClick={openEnvForm}
                >
                  {t("options.addEnv").replace(/^\+\s*/, "")}
                </Button>
              ) : null}
            </div>

            {showEnvForm ? (
              <Form
                form={envForm}
                className="env-form"
                layout="vertical"
                onFinish={(values) => void addEnv(values)}
              >
                <Form.Item
                  name="name"
                  label={t("options.envName")}
                  rules={[
                    { required: true, whitespace: true, message: t("options.envErrNameRequired") },
                    {
                      validator: (_, value) => {
                        const name = String(value || "").trim();
                        if (name && environmentsRef.current.some((env) => env.name === name)) {
                          return Promise.reject(new Error(t("options.envErrNameExists")));
                        }
                        return Promise.resolve();
                      },
                    },
                  ]}
                >
                  <Input
                    ref={envNameRef}
                    placeholder={t("options.envNamePlaceholder")}
                    autoComplete="off"
                  />
                </Form.Item>
                <Form.Item
                  name="host"
                  label={t("options.envHost")}
                  rules={[
                    {
                      validator: (_, value) => {
                        if (!normalizeHost(String(value || ""))) {
                          return Promise.reject(new Error(t("options.envErrHostRequired")));
                        }
                        return Promise.resolve();
                      },
                    },
                  ]}
                >
                  <Input placeholder={t("options.envHostPlaceholder")} autoComplete="off" />
                </Form.Item>
                <Form.Item
                  name="port"
                  label={t("options.envPort")}
                  rules={[
                    {
                      validator: (_, value) => {
                        if (!parsePortValue(value)) {
                          return Promise.reject(new Error(t("options.envErrPortInvalid")));
                        }
                        return Promise.resolve();
                      },
                    },
                  ]}
                >
                  <Input
                    type="number"
                    min={1}
                    max={65535}
                    placeholder={t("options.envPortPlaceholder")}
                  />
                </Form.Item>
                <Form.Item className="env-form-actions">
                  <Button className="primary" type="primary" htmlType="submit">
                    {t("common.save")}
                  </Button>
                  <Button className="ghost" onClick={closeEnvForm}>
                    {t("common.cancel")}
                  </Button>
                </Form.Item>
              </Form>
            ) : null}

            <div className="env-table">
              <Table<ServerProfile>
                rowKey="id"
                size="small"
                pagination={false}
                dataSource={environments}
                columns={columns}
                rowClassName={(env) => (env.id === activeEnvId ? "is-active" : "")}
                locale={{ emptyText: t("options.envEmpty") }}
                onRow={(env) => ({
                  tabIndex: 0,
                  title: t("options.envRowTestTitle"),
                  onClick: () => void testEnv(env.id),
                  onKeyDown: (event) => {
                    if (event.key === "Enter" || event.key === " ") {
                      event.preventDefault();
                      void testEnv(env.id);
                    }
                  },
                })}
              />
            </div>
          </div>

          {!connected ? (
            <Button type="link" className="link-button clear-code" onClick={() => void handleClearCode()}>
              {t("options.clearCode")}
            </Button>
          ) : null}
        </Card>

        <Card className="options-card" title={t("options.languageTitle")}>
          <Select
            className="language-select"
            value={locale}
            options={supported.map((item) => ({ value: item, label: LOCALE_LABELS[item] }))}
            onChange={(value) => void setLocale(value)}
          />
        </Card>

        <Card className="options-card" title={t("options.codeNoteTitle")}>
          <p className="foot-note">{t("options.codeNote1")}</p>
          <p className="foot-note">{t("options.codeNote2")}</p>
        </Card>

        <Card className="options-card" title={t("options.usageTitle")}>
          <p className="foot-note">{t("options.usage1")}</p>
          <p className="foot-note">
            <span>{t("options.openWeb")}</span>
            <a href={serverUrl} target="_blank" rel="noreferrer">
              {t("options.openWebLink")}
            </a>
          </p>
        </Card>
      </main>
    </div>
  );
}
