import { request } from "../utils/request";
import type { OAuthClientInfo, PageResult, SsoSession } from "./types";

/** 浏览器扩展固定 ID（与 extension/manifest.json 的 key 对应），用于回调页通知扩展。 */
export const OAUTH_EXTENSION_ID =
  (import.meta.env.VITE_OAUTH_EXTENSION_ID || "pgcghgncjnddbnelkgoocapapkcffocj").trim();

interface ChromeRuntime {
  sendMessage?: (
    extensionId: string,
    message: unknown,
    callback?: (response: { ok?: boolean } | undefined) => void,
  ) => void;
  lastError?: { message?: string };
}

/** 通知浏览器扩展当前账号已退出登录，清除其保存的 OAuth 2.1 令牌与待处理授权。 */
export function notifyExtensionLogout() {
  const runtime = (window as Window & { chrome?: { runtime?: ChromeRuntime } }).chrome?.runtime;
  if (!runtime || typeof runtime.sendMessage !== "function") {
    return;
  }
  try {
    runtime.sendMessage(
      OAUTH_EXTENSION_ID,
      { type: "resumetrail:oauth-logout" },
      () => {
        // 读取 lastError 避免控制台未检查错误警告；扩展未安装时忽略。
        void runtime.lastError;
      },
    );
  } catch {
    // 扩展不可用时忽略。
  }
}

/** 对应后端 OAuthBridgeController / OAuthSsoController。 */
export const oauthApi = {
  /** 查询 OAuth 2.1 客户端元数据，供统一登录/授权确认页动态展示。 */
  clientInfo(clientId: string) {
    const search = new URLSearchParams();
    search.set("client_id", clientId);
    return request<OAuthClientInfo>(`/oauth/client-info?${search.toString()}`);
  },
  /** 把当前网页登录态桥接为 OAuth 授权服务器的浏览器会话（HttpSession）。 */
  createBrowserSession() {
    return request<{ ok: boolean }>("/oauth/session", { method: "POST" });
  },
  /** 分页查询当前账号在线的 OAuth 2.1 单点登录会话。 */
  ssoSessions(params: { page?: number; pageSize?: number } = {}) {
    const search = new URLSearchParams();
    search.set("page", String(params.page ?? 1));
    search.set("pageSize", String(params.pageSize ?? 10));
    return request<PageResult<SsoSession>>(`/account/sso?${search.toString()}`);
  },
  /** 退出指定单点登录会话：删除 OAuth 会话 ID 与登录会话，访问令牌立即失效。 */
  logoutSsoSession(id: string) {
    return request<{ revoked: boolean }>(`/account/sso/${encodeURIComponent(id)}/logout`, {
      method: "POST",
    });
  },
};
