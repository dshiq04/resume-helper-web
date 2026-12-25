import { useEffect, useMemo, useState } from "react";
import { Alert, App as AntdApp, Avatar, Button, Checkbox, Dropdown, Tag } from "antd";
import {
  CheckOutlined,
  CloseOutlined,
  DoubleRightOutlined,
  DownOutlined,
  GlobalOutlined,
  LogoutOutlined,
} from "@ant-design/icons";
import { useNavigate, useSearchParams } from "react-router-dom";
import { oauthApi } from "../api/oauth";
import type { OAuthClientInfo } from "../api/types";
import { oauthUrl } from "../utils/request";
import { useAuth } from "../context/AuthContext";
import { LANGUAGES, useI18n } from "../i18n";
import { APP_NAME } from "../utils/appInfo";

/**
 * OAuth 2.1 授权确认页（React 前后端分离页面）。
 * 授权服务器要求用户确认时跳转到这里，展示申请授权的应用与权限范围；
 * 权限范围支持多选，提交时只授予用户勾选的 scope。
 * 同意或拒绝均以标准表单 POST 提交回 /oauth2/authorize，由授权服务器完成后续跳转。
 */
export function OAuthConsentPage() {
  const { t, lang, setLang } = useI18n();
  const { message } = AntdApp.useApp();
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const clientId = params.get("client_id") ?? "";
  const state = params.get("state") ?? "";
  const scopeParam = params.get("scope") ?? "";
  const scopes = useMemo(() => {
    const preferred = [
      "dashboard",
      "applications",
      "resumes",
      "job_fairs",
      "shares",
      "statistics",
      "trash",
    ];
    const unique = Array.from(new Set(
      scopeParam.split(/\s+/).map((item) => item.trim()).filter(Boolean),
    ));
    return unique.sort((left, right) => {
      const leftIndex = preferred.indexOf(left);
      const rightIndex = preferred.indexOf(right);
      return (leftIndex < 0 ? 999 : leftIndex) - (rightIndex < 0 ? 999 : rightIndex);
    });
  }, [scopeParam]);
  const [selectedScopes, setSelectedScopes] = useState<string[]>([]);
  const [clientInfo, setClientInfo] = useState<OAuthClientInfo | null>(null);
  const valid = clientId !== "" && state !== "";
  const clientName = clientInfo?.clientName || clientId || t("oauth.clientName");
  const scopeLabel = (scope: string) => {
    const key = `oauth.scope.${scope}`;
    const label = t(key);
    return label === key ? scope : label;
  };

  useEffect(() => {
    setSelectedScopes(scopes);
  }, [scopes]);

  useEffect(() => {
    if (!clientId) {
      setClientInfo(null);
      return;
    }
    let cancelled = false;
    void oauthApi
      .clientInfo(clientId)
      .then((info) => {
        if (!cancelled) {
          setClientInfo(info);
        }
      })
      .catch(() => {
        if (!cancelled) {
          setClientInfo(null);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [clientId]);

  const allSelected = scopes.length > 0 && selectedScopes.length === scopes.length;
  const indeterminate = selectedScopes.length > 0 && selectedScopes.length < scopes.length;
  const accountName = user?.displayName || user?.username || t("oauth.consentUserFallback");
  const avatarInitial = accountName ? Array.from(accountName)[0] : "?";
  const [loggingOut, setLoggingOut] = useState(false);

  const handleLogout = async () => {
    if (loggingOut) return;
    setLoggingOut(true);
    try {
      await logout();
    } catch {
      // 本地登录态已由 logout 清理，继续返回登录页。
    } finally {
      setLoggingOut(false);
      navigate("/login", { replace: true });
    }
  };

  const submit = (approve: boolean) => {
    if (approve && selectedScopes.length === 0) {
      message.warning(t("oauth.consentSelectAtLeastOne"));
      return;
    }
    const form = document.createElement("form");
    form.method = "POST";
    form.action = oauthUrl("/oauth2/authorize");
    form.style.display = "none";
    const add = (name: string, value: string) => {
      const input = document.createElement("input");
      input.type = "hidden";
      input.name = name;
      input.value = value;
      form.appendChild(input);
    };
    add("client_id", clientId);
    add("state", state);
    if (approve) {
      selectedScopes.forEach((scope) => add("scope", scope));
    }
    document.body.appendChild(form);
    form.submit();
    form.remove();
  };

  return (
    <div className="login-page oauth-consent-page">
      <section className="login-editorial">
        <div className="login-brand">
          <img className="brand-logo is-large" src="/logo.svg" alt={APP_NAME} />
          <div>
            <strong>{APP_NAME}</strong>
            <span>RESUMETRAIL</span>
          </div>
        </div>
        <div className="editorial-body">
          <span className="eyebrow">OAUTH 2.1</span>
          <h1>{t("oauth.consentHeroTitle")}</h1>
          <p>{t("oauth.consentHeroDesc")}</p>
          <ul className="editorial-list">
            <li>{t("oauth.consentPoint1")}</li>
            <li>{t("oauth.consentPoint2")}</li>
            <li>{t("oauth.consentPoint3")}</li>
          </ul>
        </div>
        <div className="editorial-foot">
          <span>{t("login.selfHosted")}</span>
          <span>OAuth 2.1 · PKCE</span>
        </div>
      </section>

      <section className="login-panel">
        <div className="login-toolbar">
          <Dropdown
            trigger={["click"]}
            placement="bottomRight"
            menu={{
              items: [
                {
                  key: "language",
                  icon: <GlobalOutlined />,
                  label: t("settings.language"),
                  children: LANGUAGES.map((item) => ({
                    key: `lang:${item.value}`,
                    label: item.label,
                    icon: item.value === lang ? <CheckOutlined /> : undefined,
                  })),
                },
                { type: "divider" },
                {
                  key: "logout",
                  danger: true,
                  icon: <LogoutOutlined />,
                  label: t("nav.logout"),
                },
              ],
              onClick: ({ key }) => {
                if (key.startsWith("lang:")) {
                  setLang(key.slice(5) as typeof lang);
                  return;
                }
                if (key === "logout") {
                  void handleLogout();
                }
              },
            }}
          >
            <button type="button" className="oauth-user-trigger">
              <Avatar size={28} src={user?.avatarUrl || undefined}>
                {avatarInitial}
              </Avatar>
              <span>{accountName}</span>
              <DownOutlined />
            </button>
          </Dropdown>
        </div>
        <div className="login-form-wrap oauth-consent-wrap">
          {!valid ? (
            <Alert type="error" showIcon message={t("oauth.consentInvalid")} />
          ) : (
            <>
              <div className="login-heading">
                <span className="eyebrow">{t("oauth.consentEyebrow")}</span>
                <h2>{t("oauth.consentTitle")}</h2>
                <p>{t("oauth.consentSubtitle")}</p>
              </div>
              <div className="oauth-consent-party-card">
                <div className="oauth-party oauth-party-user">
                  <Avatar size={46} src={user?.avatarUrl || undefined} className="oauth-party-avatar">
                    {avatarInitial}
                  </Avatar>
                  <div className="oauth-party-meta">
                    <strong>{accountName}</strong>
                    <span>
                      {user?.username ? `@${user.username}` : t("oauth.consentUserLabel")}
                    </span>
                  </div>
                </div>
                <div className="oauth-party-arrow" aria-hidden="true">
                  <DoubleRightOutlined />
                </div>
                <div className="oauth-party oauth-party-app">
                  <img
                    className="oauth-client-icon oauth-client-logo"
                    src={clientInfo?.imageUrl || "/logo.svg"}
                    alt={APP_NAME}
                  />
                  <div className="oauth-party-meta">
                    <strong>{clientName}</strong>
                    <span>{t("oauth.clientIdLabel")}: {clientId}</span>
                  </div>
                </div>
              </div>
              <p className="oauth-consent-question">
                {t("oauth.consentQuestion", { client: clientName })}
              </p>
              <div className="oauth-scope-toolbar">
                <Checkbox
                  checked={allSelected}
                  indeterminate={indeterminate}
                  onChange={(event) => setSelectedScopes(event.target.checked ? scopes : [])}
                >
                  {t("oauth.consentSelectAll")}
                </Checkbox>
                <span>
                  {t("oauth.consentSelectedCount", {
                    selected: selectedScopes.length,
                    total: scopes.length,
                  })}
                </span>
              </div>
              <div className="oauth-scope-list">
                {scopes.map((scope) => {
                  const checked = selectedScopes.includes(scope);
                  return (
                    <label
                      className={`oauth-scope-item${checked ? " is-checked" : ""}`}
                      key={scope}
                    >
                      <Checkbox
                        checked={checked}
                        onChange={(event) => {
                          setSelectedScopes((current) => event.target.checked
                            ? Array.from(new Set([...current, scope]))
                            : current.filter((item) => item !== scope));
                        }}
                      />
                      <div>
                        <strong>{scopeLabel(scope)}</strong>
                        <span>{scope}</span>
                      </div>
                      <Tag bordered={false}>{checked ? t("oauth.scopeGranted") : t("oauth.scopeDenied")}</Tag>
                    </label>
                  );
                })}
              </div>
              <div className="oauth-consent-actions">
                <Button
                  type="primary"
                  size="large"
                  block
                  className="login-submit"
                  icon={<CheckOutlined />}
                  disabled={selectedScopes.length === 0}
                  onClick={() => submit(true)}
                >
                  {t("oauth.consentApprove")}
                </Button>
                <Button
                  size="large"
                  block
                  icon={<CloseOutlined />}
                  onClick={() => submit(false)}
                >
                  {t("oauth.consentDeny")}
                </Button>
              </div>
              <p className="oauth-consent-note">{t("oauth.consentNote")}</p>
            </>
          )}
        </div>
        <div className="login-panel-foot">
          <span className="oauth-protocol-badge">OAUTH2.1</span>
        </div>
      </section>
    </div>
  );
}
