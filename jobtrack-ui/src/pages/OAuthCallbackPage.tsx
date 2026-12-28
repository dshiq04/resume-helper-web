import { useEffect, useRef, useState } from "react";
import { Alert, Button, Spin } from "antd";
import { useNavigate, useSearchParams } from "react-router-dom";
import { OAUTH_EXTENSION_ID } from "../api/oauth";
import { useI18n } from "../i18n";
import {
  clearPendingOAuthLogin,
  completeAigcOAuthLogin,
  getPendingOAuthState,
} from "../utils/aigc-oauth";

interface ChromeRuntime {
  sendMessage?: (
    extensionId: string,
    message: unknown,
    callback?: (response: { ok?: boolean; error?: string } | undefined) => void,
  ) => void;
  lastError?: { message?: string };
}

type CallbackMode = "extension" | "resource";

/**
 * 统一的 OAuth 2.1 回调页：
 * - 浏览器扩展发起授权：把授权码 / state 交给扩展后台换取并保存令牌；
 * - 任意 OAuth 2.1 资源接入方/网页客户端发起授权：使用本地 PKCE verifier 换取 access_token。
 */
export function OAuthCallbackPage() {
  const { t } = useI18n();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const code = params.get("code") ?? "";
  const state = params.get("state") ?? "";
  const error = params.get("error") ?? "";
  const errorDescription = params.get("error_description") ?? "";
  const [mode, setMode] = useState<CallbackMode>("extension");
  const [status, setStatus] = useState<"processing" | "success" | "error">("processing");
  const [message, setMessage] = useState("");
  const [returnTo, setReturnTo] = useState("/ai");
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

    // 网页/资源客户端统一 PKCE 回调流程：只有 pending 的 state 与回调 state 匹配
    // 才按网页客户端处理，避免残留 pending 把扩展回调误判成资源客户端回调。
    const pendingState = getPendingOAuthState();
    const isResourceCallback = pendingState !== null
      && (!state || pendingState === state);
    if (isResourceCallback) {
      setMode("resource");
      if (error) {
        clearPendingOAuthLogin();
        setStatus("error");
        setMessage(errorDescription || error);
        return;
      }
      if (!code || !state) {
        clearPendingOAuthLogin();
        setStatus("error");
        setMessage(t("oauth.callbackMissingCode"));
        return;
      }
      void completeAigcOAuthLogin(code, state)
        .then((result) => {
          setReturnTo(result.returnTo || "/ai");
          setStatus("success");
        })
        .catch((caught) => {
          clearPendingOAuthLogin();
          setStatus("error");
          setMessage(caught instanceof Error && caught.message === "oauth_session_expired"
            ? t("oauth.callbackMissingCode")
            : t("oauth.callbackFailed"));
        });
      return;
    }

    // 浏览器扩展回调流程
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

  const isResource = mode === "resource";

  /** 授权完成后的返回逻辑：新标签页授权时聚焦并关闭新标签，回到原页面；否则在当前页跳回。 */
  const returnToOrigin = () => {
    if (isResource) {
      const opener = window.opener as Window | null;
      if (opener && !opener.closed) {
        opener.focus();
        window.close();
        return;
      }
      navigate(returnTo || "/ai", { replace: true });
      return;
    }
    closePage();
  };

  // 新标签页完成 OAuth 授权后自动回到原页面。
  useEffect(() => {
    if (mode !== "resource" || status !== "success") return;
    const opener = window.opener as Window | null;
    if (!opener || opener.closed) return;
    const timer = window.setTimeout(() => {
      opener.focus();
      window.close();
    }, 500);
    return () => window.clearTimeout(timer);
  }, [mode, status]);

  // 统一页面：无论扩展还是 AIGC 等资源接入方，授权完成后的视觉与文案保持一致。
  const heroTitle = t("oauth.callbackTitle");
  const heroDesc = t("oauth.consentHeroDesc");
  const processingText = t("oauth.callbackProcessing");
  const successText = t("oauth.callbackSuccess");
  const failedText = t("oauth.callbackFailed");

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
          <h1>{heroTitle}</h1>
          <p>{heroDesc}</p>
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
              <p>{processingText}</p>
            </div>
          )}
          {status === "success" && (
            <>
              <Alert type="success" showIcon message={successText} />
              <Button
                type="primary"
                size="large"
                block
                style={{ marginTop: 18 }}
                onClick={returnToOrigin}
              >
                {t("oauth.callbackClose")}
              </Button>
            </>
          )}
          {status === "error" && (
            <>
              <Alert type="error" showIcon message={message || failedText} />
              <Button
                size="large"
                block
                style={{ marginTop: 18 }}
                onClick={returnToOrigin}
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
