import { useEffect, useRef } from "react";
import { App as AntdApp } from "antd";
import { useNavigate } from "react-router-dom";
import { apiUrl, getToken, isTokenExpired, ApiError } from "../utils/request";
import { authApi } from "../api/auth";
import { useAuth } from "../context/AuthContext";
import { useI18n } from "../i18n";
import { useAppSelector } from "../store/hooks";

interface NotificationPushPayload {
  notificationId: string;
  title: string;
  preview?: string;
  senderName?: string;
  publishedAt?: string;
  recipientType?: string;
  recipientIds?: string[];
}

/**
 * 通知实时推送桥：
 * 登录后通过 SSE 连接 `/api/notifications/stream`，收到 RabbitMQ 投递的通知事件时
 * 同时触发网页内通知（Ant Design Notification）与浏览器级系统通知（Web Notifications API）。
 */
export function NotificationStreamBridge() {
  const { user } = useAuth();
  const { t } = useI18n();
  const { notification } = AntdApp.useApp();
  const navigate = useNavigate();
  const userId = user?.id;
  const browserNotificationEnabled = useAppSelector((state) =>
    Boolean(state.meta.preferences?.browserNotificationEnabled),
  );
  const browserEnabledRef = useRef(browserNotificationEnabled);
  browserEnabledRef.current = browserNotificationEnabled;

  useEffect(() => {
    if (!userId) return;
    if (!getToken()) return;

    let stopped = false;
    let source: EventSource | null = null;
    let retryTimer: number | null = null;
    let retries = 0;

    const openDetail = () => {
      navigate("/notifications");
    };

    const showBrowserNotification = (payload: NotificationPushPayload) => {
      if (!browserEnabledRef.current) {
        return;
      }
      if (typeof window === "undefined" || !("Notification" in window)) {
        return;
      }
      if (Notification.permission !== "granted") {
        return;
      }
      const title = payload.title || t("notification.newNotification");
      const body = `${payload.senderName ? `${payload.senderName}：` : ""}${
        payload.preview || ""
      }`.trim();
      const options: NotificationOptions = {
        body,
        icon: "/logo.svg",
        badge: "/logo.svg",
        tag: `jobtrack-notification-${payload.notificationId}`,
        data: { url: "/notifications" },
      };
      const fallback = () => {
        try {
          const browserNotification = new Notification(title, options);
          browserNotification.onclick = () => {
            window.focus();
            browserNotification.close();
            openDetail();
          };
        } catch {
          // 某些浏览器环境禁止直接构造 Notification，忽略即可，网页内通知仍会展示。
        }
      };
      if ("serviceWorker" in navigator) {
        void navigator.serviceWorker
          .getRegistration()
          .then((registration) => {
            if (!registration) {
              fallback();
              return;
            }
            registration.showNotification(title, options).catch(fallback);
          })
          .catch(fallback);
        return;
      }
      fallback();
    };

    const showNotification = (payload: NotificationPushPayload) => {
      const description = `${payload.senderName ? `${payload.senderName}：` : ""}${
        payload.preview || ""
      }`.trim();
      notification.open({
        key: `jobtrack-notification-${payload.notificationId}`,
        message: payload.title || t("notification.newNotification"),
        description: description || t("notification.newNotification"),
        duration: 8,
        placement: "topRight",
        onClick: () => {
          notification.destroy(`jobtrack-notification-${payload.notificationId}`);
          openDetail();
        },
      });
      window.dispatchEvent(
        new CustomEvent("jobtrack:notification", { detail: payload }),
      );
      showBrowserNotification(payload);
    };

    const connect = () => {
      if (stopped) return;
      const currentToken = getToken();
      if (!currentToken || isTokenExpired(currentToken)) {
        // 令牌已过期或已清理：静默停止重连，避免携带失效令牌反复触发鉴权异常。
        stopped = true;
        return;
      }
      const url = `${apiUrl("/notifications/stream")}?token=${encodeURIComponent(currentToken)}`;
      source = new EventSource(url);
      source.addEventListener("connected", () => {
        retries = 0;
      });
      source.addEventListener("notification", (event) => {
        try {
          const payload = JSON.parse((event as MessageEvent<string>).data) as NotificationPushPayload;
          if (payload?.notificationId) {
            showNotification(payload);
          }
        } catch {
          // 非 JSON 事件忽略。
        }
      });
      source.onerror = () => {
        source?.close();
        source = null;
        if (stopped) return;
        if (isTokenExpired()) {
          stopped = true;
          return;
        }
        // 探测当前会话：令牌过期 / 会话被踢出（401/403）时清理登录态并停止重连，
        // 网络抖动或服务端临时不可用时继续按退避策略重试。
        void authApi
          .me()
          .catch((error) => {
            if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
              stopped = true;
            }
          })
          .then(() => {
            if (stopped) return;
            const nextToken = getToken();
            if (!nextToken || isTokenExpired(nextToken)) {
              stopped = true;
              return;
            }
            const delay = Math.min(30_000, 1000 * 2 ** Math.min(retries, 4));
            retries += 1;
            retryTimer = window.setTimeout(connect, delay);
          });
      };
    };

    connect();
    return () => {
      stopped = true;
      if (retryTimer !== null) {
        window.clearTimeout(retryTimer);
      }
      source?.close();
    };
  }, [navigate, notification, t, userId]);

  return null;
}
