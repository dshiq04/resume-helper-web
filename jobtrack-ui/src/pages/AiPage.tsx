import { useCallback, useEffect, useState } from "react";
import { Button, Spin } from "antd";
import {
  AimOutlined,
  ArrowLeftOutlined,
  FileTextOutlined,
  MessageOutlined,
  ThunderboltOutlined,
} from "@ant-design/icons";
import { useNavigate } from "react-router-dom";
import { aigcApi, type AigcHealth, type AigcUser } from "../api/aigc";
import { useI18n } from "../i18n";
import aigcLogo from "../assets/aigc-logo.svg";
import {
  AIGC_EXPIRES_AT_KEY,
  AIGC_REFRESH_TOKEN_KEY,
  AIGC_TOKEN_KEY,
  ensureAigcAccessToken,
  getAigcAccessToken,
  logoutAigcOAuthSession,
  startAigcOAuthLogin,
} from "../utils/aigc-oauth";
import { errorMessage } from "../utils/errors";

const FEATURES = [
  {
    key: "resume",
    icon: <FileTextOutlined />,
    titleKey: "ai.feature1.title",
    descKey: "ai.feature1.desc",
  },
  {
    key: "match",
    icon: <AimOutlined />,
    titleKey: "ai.feature2.title",
    descKey: "ai.feature2.desc",
  },
  {
    key: "interview",
    icon: <MessageOutlined />,
    titleKey: "ai.feature3.title",
    descKey: "ai.feature3.desc",
  },
];

/**
 * AI 功能预留页：以独立的未来感暗色视觉呈现「AI模式正在开发中」，
 * 与其余暖色编辑风业务页面形成明显区分。
 */
export function AiPage() {
  const { t } = useI18n();
  const navigate = useNavigate();
  const [serviceState, setServiceState] = useState<"checking" | "online" | "offline">(
    "checking",
  );
  const [health, setHealth] = useState<AigcHealth | null>(null);
  const [loginState, setLoginState] = useState<
    "idle" | "checking" | "starting" | "authenticated" | "unauthenticated"
  >("idle");
  const [aigcUser, setAigcUser] = useState<AigcUser | null>(null);
  const [loginError, setLoginError] = useState("");
  const [loggingOut, setLoggingOut] = useState(false);

  const checkService = useCallback(async () => {
    setServiceState("checking");
    try {
      const result = await aigcApi.health();
      if (result.status !== "ok") {
        throw new Error("AIGC service is not healthy");
      }
      setHealth(result);
      setServiceState("online");
    } catch {
      setHealth(null);
      setServiceState("offline");
    }
  }, []);

  const checkLogin = useCallback(async () => {
    let token = getAigcAccessToken();
    if (!token) {
      try {
        token = await ensureAigcAccessToken();
      } catch {
        token = "";
      }
    }
    if (!token) {
      setAigcUser(null);
      setLoginState("unauthenticated");
      return;
    }
    setLoginState("checking");
    setLoginError("");
    try {
      const user = await aigcApi.me();
      setAigcUser(user);
      setLoginState("authenticated");
    } catch (caught) {
      setAigcUser(null);
      setLoginState("unauthenticated");
      setLoginError(errorMessage(caught));
    }
  }, []);

  const startLoginTest = useCallback(async () => {
    setLoginError("");
    setLoginState("starting");
    try {
      await startAigcOAuthLogin("/ai");
      await checkLogin();
    } catch (caught) {
      setLoginState("unauthenticated");
      setLoginError(errorMessage(caught));
    }
  }, [checkLogin]);

  const logoutLoginTest = useCallback(async () => {
    setLoggingOut(true);
    try {
      await logoutAigcOAuthSession();
    } finally {
      setAigcUser(null);
      setLoginError("");
      setLoginState("unauthenticated");
      setLoggingOut(false);
    }
  }, []);

  useEffect(() => {
    void checkService();
    void checkLogin();
  }, [checkService, checkLogin]);

  // 授权回调页在新标签页写入令牌后，原页面监听 storage 事件自动更新登录状态。
  useEffect(() => {
    const handleStorage = (event: StorageEvent) => {
      if (
        event.key === null
        || event.key === AIGC_TOKEN_KEY
        || event.key === AIGC_REFRESH_TOKEN_KEY
        || event.key === AIGC_EXPIRES_AT_KEY
      ) {
        void checkLogin();
      }
    };
    window.addEventListener("storage", handleStorage);
    return () => window.removeEventListener("storage", handleStorage);
  }, [checkLogin]);

  const serviceLabel =
    serviceState === "checking"
      ? t("ai.service.checking")
      : serviceState === "online"
        ? t("ai.service.online")
        : t("ai.service.offline");

  return (
    <section className="ai-page" aria-labelledby="ai-page-title">
      <div className="ai-page-bg" aria-hidden="true">
        <span className="ai-orb ai-orb-one" />
        <span className="ai-orb ai-orb-two" />
        <span className="ai-orb ai-orb-three" />
        <span className="ai-stars" />
        <span className="ai-grid" />
      </div>

      <div className="ai-page-content">
        <div className="ai-topline">
          <span className="ai-pill">
            <span className="ai-pill-dot" />
            {t("ai.badge")}
          </span>
          <button
            type="button"
            className="ai-back"
            onClick={() => navigate("/dashboard")}
          >
            <ArrowLeftOutlined />
            <span>{t("ai.back")}</span>
          </button>
        </div>

        <div className="ai-hero">
          <div className="ai-emblem" aria-hidden="true">
            <span className="ai-ring ai-ring-outer" />
            <span className="ai-ring ai-ring-inner" />
            <span className="ai-core">
              <img className="ai-core-logo" src={aigcLogo} alt="" aria-hidden="true" />
            </span>
            <span className="ai-spark ai-spark-one" />
            <span className="ai-spark ai-spark-two" />
            <span className="ai-spark ai-spark-three" />
          </div>

          <p className="ai-eyebrow">
            <ThunderboltOutlined />
            <span>{t("ai.eyebrow")}</span>
          </p>
          <h1 id="ai-page-title" className="ai-title">
            {t("ai.title")}
          </h1>
          <p className="ai-subtitle">{t("ai.subtitle")}</p>

          <div className="ai-progress" role="status">
            <span className="ai-progress-track" aria-hidden="true">
              <span className="ai-progress-bar" />
            </span>
            <span>{t("ai.progress")}</span>
          </div>

          <div
            className={`ai-service ai-service-${serviceState}`}
            role="status"
            aria-live="polite"
          >
            <span className="ai-service-dot" aria-hidden="true" />
            <span className="ai-service-label">{t("ai.service.title")}</span>
            <span className="ai-service-state">{serviceLabel}</span>
            {serviceState === "online" && health && (
              <span className="ai-service-meta">
                {health.version} · {health.env}
              </span>
            )}
            {serviceState === "offline" && (
              <button
                type="button"
                className="ai-service-retry"
                onClick={() => void checkService()}
              >
                {t("common.retry")}
              </button>
            )}
          </div>

          <div className="ai-login-test" aria-live="polite">
            <div className="ai-login-test-head">
              <div>
                <span className="ai-login-test-eyebrow">OAUTH 2.1 · RESOURCE SERVER</span>
                <h2>{t("ai.login.title")}</h2>
                <p>{t("ai.login.desc")}</p>
              </div>
              <div className="ai-login-test-actions">
                <Button
                  type="primary"
                  loading={loginState === "checking" || loginState === "starting"}
                  onClick={() => void startLoginTest()}
                >
                  {loginState === "authenticated"
                    ? t("ai.login.relogin")
                    : t("ai.login.button")}
                </Button>
                {loginState === "authenticated" && (
                  <Button loading={loggingOut} onClick={() => void logoutLoginTest()}>
                    {t("ai.login.clear")}
                  </Button>
                )}
              </div>
            </div>
            <div className={`ai-login-test-status ai-login-test-status-${loginState}`}>
              {loginState === "checking" && (
                <>
                  <Spin size="small" />
                  <span>{t("ai.login.checking")}</span>
                </>
              )}
              {loginState === "authenticated" && aigcUser && (
                <span>
                  {t("ai.login.success", {
                    account: aigcUser.displayName || aigcUser.username,
                  })}
                  {aigcUser.tenantName ? ` · ${aigcUser.tenantName}` : ""}
                </span>
              )}
              {(loginState === "unauthenticated" || loginState === "idle") && (
                <span>
                  {loginError
                    ? t("ai.login.failed", { message: loginError })
                    : t("ai.login.notLoggedIn")}
                </span>
              )}
              {loginState === "starting" && <span>{t("ai.login.starting")}</span>}
            </div>
          </div>
        </div>

        <ul className="ai-features">
          {FEATURES.map((feature) => (
            <li key={feature.key} className="ai-feature">
              <span className="ai-feature-icon" aria-hidden="true">
                {feature.icon}
              </span>
              <div className="ai-feature-text">
                <h2 className="ai-feature-title">{t(feature.titleKey)}</h2>
                <p className="ai-feature-desc">{t(feature.descKey)}</p>
              </div>
            </li>
          ))}
        </ul>
      </div>
    </section>
  );
}
