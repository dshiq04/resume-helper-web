import { useEffect, useMemo, useState } from "react";
import { Alert, App as AntdApp, Button, Checkbox, Tag } from "antd";
import { CheckOutlined, CloseOutlined, SafetyCertificateOutlined } from "@ant-design/icons";
import { useSearchParams } from "react-router-dom";
import { oauthUrl } from "../api/client";
import { useI18n } from "../i18n";
import { APP_NAME } from "../utils/appInfo";

/**
 * OAuth 2.1 授权确认页（React 前后端分离页面）。
 * 授权服务器要求用户确认时跳转到这里，展示申请授权的应用与权限范围；
 * 权限范围支持多选，提交时只授予用户勾选的 scope。
 * 同意或拒绝均以标准表单 POST 提交回 /oauth2/authorize，由授权服务器完成后续跳转。
 */
export function OAuthConsentPage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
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
  const valid = clientId !== "" && state !== "";

  useEffect(() => {
    setSelectedScopes(scopes);
  }, [scopes]);

  const allSelected = scopes.length > 0 && selectedScopes.length === scopes.length;
  const indeterminate = selectedScopes.length > 0 && selectedScopes.length < scopes.length;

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
              <div className="oauth-client-card">
                <div className="oauth-client-icon">
                  <SafetyCertificateOutlined />
                </div>
                <div className="oauth-client-meta">
                  <strong>{t("oauth.clientName")}</strong>
                  <span>{t("oauth.clientIdLabel")}: {clientId}</span>
                </div>
              </div>
              <p className="oauth-consent-question">
                {t("oauth.consentQuestion", { client: t("oauth.clientName") })}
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
                        <strong>{t(`oauth.scope.${scope}`)}</strong>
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
