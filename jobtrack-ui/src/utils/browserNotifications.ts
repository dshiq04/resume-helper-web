export type BrowserPermissionState = NotificationPermission | "unsupported";

/** 当前浏览器是否支持系统级通知。 */
export function isBrowserNotificationSupported() {
  return typeof window !== "undefined" && "Notification" in window;
}

/** 读取当前浏览器通知权限状态。 */
export function getBrowserNotificationPermission(): BrowserPermissionState {
  if (!isBrowserNotificationSupported()) {
    return "unsupported";
  }
  return Notification.permission;
}

/** 请求浏览器通知权限，返回请求后的权限状态。 */
export async function requestBrowserNotificationPermission(): Promise<BrowserPermissionState> {
  if (!isBrowserNotificationSupported()) {
    return "unsupported";
  }
  if (Notification.permission === "granted" || Notification.permission === "denied") {
    return Notification.permission;
  }
  try {
    return await Notification.requestPermission();
  } catch {
    return "unsupported";
  }
}
