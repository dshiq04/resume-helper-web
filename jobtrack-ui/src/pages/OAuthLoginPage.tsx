import { useEffect, useRef, useState } from "react";
import { Alert, Button, Result, Spin } from "antd";
import { useNavigate, useSearchParams } from "react-router-dom";
import { oauthApi } from "../api/oauth";
import { useAuth } from "../context/AuthContext";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { LoginPage } from "./LoginPage";

/** 仅允许跳回本系统 OAuth 授权端点，避免开放重定向。 */
function isSafeAuthorizeReturn(value: string) {
  try {
    const url = new URL(value);
    return (url.protocol === "http:" || url.protocol === "https:")
      && url.pathname.startsWith("/oauth2/authorize");
  } catch {
    return false;
  }
}

/**
 * OAuth 2.1 登录桥接页。
 *
 * <p>浏览器扩展打开 {@code /oauth2/authorize} 后，若未登录会被重定向到本页面。
 * 这里复用现有 React 登录页（含图形验证码与 2FA 二次验证）；登录成功后把网页 JWT
 * 桥接为后端 HttpSession，再跳回原始授权请求继续授权确认流程。</p>
 */
export function OAuthLoginPage() {
  const { t } = useI18n();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const returnUrl = params.get("return") ?? "";
  const { user, loading } = useAuth();
  const bridgingRef = useRef(false);
  const [bridging, setBridging] = useState(false);
  const [error, setError] = useState("");
  const validReturn = returnUrl !== "" && isSafeAuthorizeReturn(returnUrl);

  useEffect(() => {
    if (!validReturn || loading || !user || bridgingRef.current) {
      return;
    }
    bridgingRef.current = true;
    setBridging(true);
    setError("");
    void oauthApi
      .createBrowserSession()
      .then(() => {
        window.location.href = returnUrl;
      })
      .catch((caught) => {
        bridgingRef.current = false;
        setBridging(false);
        setError(errorMessage(caught));
      });
  }, [loading, returnUrl, user, validReturn]);

  if (!validReturn) {
    return (
      <div className="oauth-standalone">
        <div className="oauth-standalone-card">
          <Result
            status="500"
            title={t("oauth.invalidReturnTitle")}
            subTitle={t("oauth.invalidReturnSubtitle")}
            extra={(
              <Button type="primary" onClick={() => navigate("/")}>
                {t("common.backHome")}
              </Button>
            )}
          />
        </div>
      </div>
    );
  }

  if (loading || user) {
    return (
      <div className="oauth-standalone">
        <div className="oauth-standalone-card">
          {error ? (
            <>
              <Alert type="error" showIcon message={error} />
              <Button
                type="primary"
                style={{ marginTop: 16 }}
                onClick={() => {
                  bridgingRef.current = false;
                  setError("");
                  window.location.reload();
                }}
              >
                {t("common.refresh")}
              </Button>
            </>
          ) : (
            <div className="oauth-bridging">
              <Spin size="large" />
              <p>{bridging ? t("oauth.bridging") : t("oauth.redirecting")}</p>
            </div>
          )}
        </div>
      </div>
    );
  }

  return <LoginPage />;
}
