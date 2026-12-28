import { useCallback, useEffect, useState } from "react";
import { App as AntdApp, Tooltip } from "antd";
import { BellOutlined } from "@ant-design/icons";
import { useI18n } from "../i18n";
import { useAppDispatch, useAppSelector } from "../store/hooks";
import { savePreferences } from "../store/slices/metaSlice";
import {
  getBrowserNotificationPermission,
  requestBrowserNotificationPermission,
  type BrowserPermissionState,
} from "../utils/browserNotifications";
import { errorMessage } from "../utils/errors";

/**
 * 顶栏浏览器通知快捷开关：与「设置 → 浏览器通知」共用偏好配置，
 * 开启时请求浏览器权限并保存 preferences.browserNotificationEnabled。
 */
export function BrowserNotificationToggle() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const dispatch = useAppDispatch();
  const preferences = useAppSelector((state) => state.meta.preferences);
  const [permission, setPermission] = useState<BrowserPermissionState>(
    getBrowserNotificationPermission,
  );
  const [saving, setSaving] = useState(false);
  const enabled = Boolean(preferences?.browserNotificationEnabled) && permission === "granted";

  useEffect(() => {
    const refresh = () => setPermission(getBrowserNotificationPermission());
    window.addEventListener("focus", refresh);
    return () => window.removeEventListener("focus", refresh);
  }, []);

  const toggle = useCallback(async () => {
    if (saving) return;
    if (permission === "unsupported") {
      message.warning(t("notification.browserUnsupported"));
      return;
    }
    if (enabled) {
      setSaving(true);
      try {
        await dispatch(savePreferences({ browserNotificationEnabled: false })).unwrap();
        message.success(t("notification.browserDisabledToast"));
      } catch (error) {
        message.error(errorMessage(error));
      } finally {
        setSaving(false);
      }
      return;
    }
    let current: BrowserPermissionState = permission;
    if (current !== "granted") {
      current = await requestBrowserNotificationPermission();
      setPermission(current);
      if (current === "denied") {
        message.warning(t("notification.browserDenied"));
        return;
      }
      if (current === "unsupported") {
        message.warning(t("notification.browserUnsupported"));
        return;
      }
    }
    setSaving(true);
    try {
      await dispatch(savePreferences({ browserNotificationEnabled: true })).unwrap();
      message.success(t("notification.browserEnabledToast"));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSaving(false);
    }
  }, [dispatch, enabled, message, permission, saving, t]);

  const title =
    permission === "granted"
      ? enabled
        ? t("notification.browserOn")
        : t("notification.browserButton")
      : permission === "denied"
        ? t("notification.browserDenied")
        : permission === "unsupported"
          ? t("notification.browserUnsupported")
          : t("notification.browserButton");

  return (
    <Tooltip title={title}>
      <button
        type="button"
        className={`ghost-icon browser-notify-toggle${enabled ? " is-on" : ""}`}
        onClick={() => void toggle()}
        aria-label={title}
        title={title}
      >
        <BellOutlined />
      </button>
    </Tooltip>
  );
}
