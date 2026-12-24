import { useEffect } from "react";
import { App as AntdApp, Spin, Watermark } from "antd";
import { useLocation, useRoutes } from "react-router-dom";
import { useAuth } from "./context/AuthContext";
import { useI18n } from "./i18n";
import { AgreementGate } from "./components/AgreementGate";
import { NotificationStreamBridge } from "./components/NotificationStreamBridge";
import { LoginPage } from "./pages/LoginPage";
import { appRoutes } from "./route";
import { APP_NAME } from "./utils/appInfo";
import { useAppDispatch, useAppSelector } from "./store/hooks";
import { loadPreferences, refreshStats } from "./store/slices/metaSlice";
import { refreshUnreadCount, resetUnreadCount } from "./store/slices/notificationsSlice";

function AppShell() {
  const { user, loading, logout } = useAuth();
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const dispatch = useAppDispatch();
  const location = useLocation();
  const themeMode = useAppSelector((state) => state.ui.themeMode);
  const preferences = useAppSelector((state) => state.meta.preferences);
  const showWatermark = import.meta.env.VITE_SHOW_DEVELOPMENT_WATERMARK === "true";
  // 路由属性集中在 route/index.tsx，这里只负责把配置渲染成页面。
  const routeElement = useRoutes(appRoutes);

  useEffect(() => {
    document.documentElement.dataset.theme = themeMode;
  }, [themeMode]);

  // 偏好设置在登录后基本不变：仅在登录用户变化时加载一次，
  // 不再随每次路由切换重复请求；统计刷新由 jobtrack:data-changed 事件驱动。
  const userId = user?.id;
  useEffect(() => {
    if (!userId) {
      dispatch(resetUnreadCount());
      return;
    }
    void dispatch(refreshStats());
    void dispatch(loadPreferences());
    void dispatch(refreshUnreadCount());
  }, [dispatch, userId]);

  // 收到实时通知或标记已读后刷新侧边栏与仪表盘的未读通知数量。
  useEffect(() => {
    if (!userId) return;
    const refresh = () => void dispatch(refreshUnreadCount());
    window.addEventListener("jobtrack:notification", refresh);
    window.addEventListener("jobtrack:notification-read", refresh);
    return () => {
      window.removeEventListener("jobtrack:notification", refresh);
      window.removeEventListener("jobtrack:notification-read", refresh);
    };
  }, [dispatch, userId]);

  useEffect(() => {
    const handler = () => {
      if (user) void dispatch(refreshStats());
    };
    window.addEventListener("jobtrack:data-changed", handler);
    return () => window.removeEventListener("jobtrack:data-changed", handler);
  }, [dispatch, user]);

  useEffect(() => {
    if (!user || !preferences?.idleLockEnabled || preferences.idleLockMinutes <= 0) {
      return;
    }
    let timer = 0;
    const reset = () => {
      window.clearTimeout(timer);
      timer = window.setTimeout(() => {
        void logout();
        message.warning(t("error.unauthorized"));
      }, preferences.idleLockMinutes * 60_000);
    };
    const events: Array<keyof WindowEventMap> = [
      "mousemove",
      "mousedown",
      "keydown",
      "wheel",
      "touchstart",
      "scroll",
    ];
    for (const event of events) {
      window.addEventListener(event, reset, { passive: true });
    }
    reset();
    return () => {
      window.clearTimeout(timer);
      for (const event of events) {
        window.removeEventListener(event, reset);
      }
    };
  }, [logout, message, preferences, t, user]);

  // 分享页是公开只读页面：未登录访客也能查看（/resume-detail/{uuid}、
  // /job-fair-share/{uuid}）。
  const isPublicShare = location.pathname.startsWith("/resume-detail/")
    || location.pathname.startsWith("/job-fair-share/")
    || location.pathname.startsWith("/u/")
    || location.pathname.startsWith("/oauth/")
    || location.pathname.startsWith("/service-status");
  const body = isPublicShare ? (
    routeElement
  ) : loading ? (
    <div className="boot-screen">
      <img className="boot-logo" src="/logo.svg" alt={APP_NAME} />
      <Spin size="large" />
      <p>{t("common.loading")}</p>
    </div>
  ) : !user ? (
    <LoginPage />
  ) : (
    routeElement
  );

  return showWatermark ? (
    <Watermark
      className="app-watermark"
      content={import.meta.env.VITE_DEVELOPMENT_WATERMARK_CONTENT}
      gap={[140, 140]}
      rotate={-22}
      zIndex={6}
      font={{
        color:
          themeMode === "dark"
            ? "rgba(255, 255, 255, 0.13)"
            : "rgba(22, 22, 29, 0.12)",
        fontSize: 14,
      }}
      style={{ minHeight: "100vh" }}
    >
      {body}
      {user && <NotificationStreamBridge />}
      {user && <AgreementGate />}
    </Watermark>
  ) : (
    <>
      {body}
      {user && <NotificationStreamBridge />}
      {user && <AgreementGate />}
    </>
  );
}

export default function App() {
  return <AppShell />;
}
