import { useEffect, useRef, useState } from "react";
import { Alert, Button, Spin } from "antd";
import { useSearchParams } from "react-router-dom";
import { OAUTH_EXTENSION_ID } from "../api/oauth";
import { useI18n } from "../i18n";

interface ChromeRuntime {
  sendMessage?: (
    extensionId: string,
    message: unknown,
    callback?: (response: { ok?: boolean; error?: string } | undefined) => void,
  ) => void;
  lastError?: { message?: string };
}

/**
 * OAuth 2.1 浏览器回调页：授权服务器回调后跳到本页，
 * 本页通过 chrome.runtime.sendMessage 把授权码 / state 交给扩展后台，
 * 由扩展后台使用 PKCE verifier 调用 /oauth2/token 换取访问令牌并保存。
 */
export function OAuthCallbackPage() {
  const { t } = useI18n();
  const [params] = useSearchParams();
  const code = params.get("code") ?? "";
  const state = params.get("state") ?? "";
  const error = params.get("error") ?? "";
  const errorDescription = params.get("error_description") ?? "";
  const [status, setStatus] = useState<"processing" | "success" | "error">("processing");
  const [message, setMessage] = useState("");
  const sentRef = useRef(false);

  const closePage = () => {
    const runtime = (window as Window & { chrome?: { runtime?: ChromeRuntime } }).chrome?.runtime;
    if (runtime && typeof runtime.sendMessage === "function") {
      runtime.sendMessage(
        OAUTH_EXTENSION_ID,
        { type: "resumetrail:oauth-close-tab" },
        (response) => {
          const runtimeError = runtime.lastError;
          if (!runtimeError && response?.ok) {
            return;
          }
          // 扩展不可用时退回到浏览器原生关闭，再尝试跳回空白页。
          window.close();
          window.setTimeout(() => {
            if (!window.closed) {
              window.location.href = "about:blank";
            }
          }, 200);
        },
      );
      return;
    }
    window.close();
  };

  useEffect(() => {
    if (sentRef.current) return;
    sentRef.current = true;
    if (error) {
      setStatus("error");
      setMessage(errorDescription || error);
      return;
    }
    if (!code || !state) {
      setStatus("error");
      setMessage(t("oauth.callbackMissingCode"));
      return;
    }
    const runtime = (window as Window & { chrome?: { runtime?: ChromeRuntime } }).chrome?.runtime;
    if (!runtime || typeof runtime.sendMessage !== "function") {
      setStatus("error");
      setMessage(t("oauth.callbackMissingExtension"));
      return;
    }
    runtime.sendMessage(
      OAUTH_EXTENSION_ID,
      {
        type: "resumetrail:oauth-callback",
        code,
        state,
        error: error || undefined,
        errorDescription: errorDescription || undefined,
      },
      (response) => {
        const runtimeError = runtime.lastError;
        if (runtimeError) {
          setStatus("error");
          setMessage(runtimeError.message || t("oauth.callbackMissingExtension"));
          return;
        }
        if (!response || response.ok === false) {
          setStatus("error");
          setMessage(response?.error || t("oauth.callbackFailed"));
          return;
        }
        setStatus("success");
      },
    );
  }, [code, error, errorDescription, state, t]);

  return (
    <div className="login-page oauth-consent-page">
      <section className="login-editorial">
        <div className="login-brand">
          <img className="brand-logo is-large" src="/logo.svg" alt="ResumeTrail" />
          <div>
            <strong>履途 ResumeTrail</strong>
            <span>RESUMETRAIL</span>
          </div>
        </div>
        <div className="editorial-body">
          <span className="eyebrow">OAUTH 2.1</span>
          <h1>{t("oauth.callbackTitle")}</h1>
          <p>{t("oauth.consentHeroDesc")}</p>
        </div>
        <div className="editorial-foot">
          <span>OAuth 2.1 · Authorization Code + PKCE</span>
        </div>
      </section>
      <section className="login-panel">
        <div className="login-form-wrap oauth-consent-wrap">
          {status === "processing" && (
            <div className="oauth-bridging">
              <Spin size="large" />
              <p>{t("oauth.callbackProcessing")}</p>
            </div>
          )}
          {status === "success" && (
            <>
              <Alert type="success" showIcon message={t("oauth.callbackSuccess")} />
              <Button
                type="primary"
                size="large"
                block
                style={{ marginTop: 18 }}
                onClick={closePage}
              >
                {t("oauth.callbackClose")}
              </Button>
            </>
          )}
          {status === "error" && (
            <>
              <Alert type="error" showIcon message={message || t("oauth.callbackFailed")} />
              <Button
                size="large"
                block
                style={{ marginTop: 18 }}
                onClick={closePage}
              >
                {t("oauth.callbackClose")}
              </Button>
            </>
          )}
        </div>
      </section>
    </div>
  );
}
