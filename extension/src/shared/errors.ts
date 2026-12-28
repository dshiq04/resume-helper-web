import type { Translator } from "./types";

interface ErrorLike {
  code?: unknown;
  message?: unknown;
  name?: unknown;
  isAxiosError?: unknown;
}

const OAUTH_CODE_KEYS: Record<string, string> = {
  auth_cancelled: "common.msgOAuthCancelled",
  cancelled: "common.msgOAuthCancelled",
  access_denied: "common.msgOAuthDenied",
  invalid_grant: "common.msgOAuthInvalidGrant",
  invalid_token: "common.msgSsoInvalid",
  invalid_request: "common.msgOAuthInvalidRequest",
  invalid_client: "common.msgOAuthInvalidRequest",
  unsupported_response_type: "common.msgOAuthInvalidRequest",
  invalid_scope: "common.msgOAuthInvalidRequest",
  unauthorized_client: "common.msgOAuthUnauthorizedClient",
  server_error: "common.msgOAuthServerError",
  temporarily_unavailable: "common.msgOAuthServerError",
  network_error: "common.msgOffline",
  server_required: "common.msgServerRequired",
  no_pending_login: "common.msgOAuthSessionExpired",
  state_mismatch: "common.msgOAuthSessionExpired",
  missing_code: "common.msgOAuthSessionExpired",
  oauth_failed: "common.msgOAuthFailed",
  token_exchange_failed: "common.msgOAuthFailed",
  close_tab_failed: "common.msgOAuthFailed",
};

const OAUTH_MESSAGE_KEYS: Array<[string, string]> = [
  ["resource owner account is banned", "common.msgBanned"],
  ["account is banned", "common.msgBanned"],
  ["resource owner account is unavailable", "common.msgSsoDisabled"],
  ["service is under maintenance", "common.msgValidateFailed"],
  ["missing resource owner principal", "common.msgOAuthFailed"],
];

function errorText(error: unknown, field: "code" | "message"): string {
  if (typeof error === "string") {
    return field === "message" ? error.trim() : "";
  }
  if (!error || typeof error !== "object") return "";
  const value = (error as ErrorLike)[field];
  return typeof value === "string" ? value.trim() : "";
}

/** 网络异常/断网等临时性错误：用于决定显示“无法连接服务器”而非登录本身失败。 */
export function isNetworkError(error: unknown): boolean {
  if (!error || typeof error !== "object") return false;
  const record = error as ErrorLike;
  const code = errorText(error, "code").toLowerCase();
  const message = errorText(error, "message").toLowerCase();
  if (
    code === "network_error"
    || code === "err_network"
    || code === "econnrefused"
    || code === "etimedout"
    || code === "econnreset"
  ) {
    return true;
  }
  if (
    message === "network_error"
    || message === "network error"
    || message.includes("failed to fetch")
    || message.includes("load failed")
    || message.includes("networkerror")
    || message.includes("timeout")
  ) {
    return true;
  }
  return record.isAxiosError === true || record.name === "AxiosError";
}

/** 将 OAuth 回调/换取令牌失败映射到多语言文案 key，避免直接展示后端中文或内部错误码。 */
export function oauthErrorKey(
  error: unknown,
  fallbackKey = "common.msgOAuthFailed",
): string {
  const rawMessage = errorText(error, "message").toLowerCase();
  if (rawMessage) {
    for (const [needle, key] of OAUTH_MESSAGE_KEYS) {
      if (rawMessage.includes(needle)) return key;
    }
  }
  const rawCode = errorText(error, "code").toLowerCase();
  if (rawCode && OAUTH_CODE_KEYS[rawCode]) {
    return OAUTH_CODE_KEYS[rawCode];
  }
  const messageAsCode = errorText(error, "message").toLowerCase();
  if (messageAsCode && OAUTH_CODE_KEYS[messageAsCode]) {
    return OAUTH_CODE_KEYS[messageAsCode];
  }
  if (isNetworkError(error)) {
    return "common.msgOffline";
  }
  return fallbackKey;
}

export function localizeOAuthError(
  error: unknown,
  t: Translator,
  fallbackKey = "common.msgOAuthFailed",
): string {
  return t(oauthErrorKey(error, fallbackKey));
}
