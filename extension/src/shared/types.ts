export type Locale = "zh-CN" | "zh-TW" | "en" | "ja" | "ko" | "ru";

export type Category = "spring" | "autumn" | "internship" | "social";

export type EnvStatus = "idle" | "testing" | "ok" | "fail";

export type Translator = (key: string, vars?: Record<string, string | number>) => string;

export interface ServerProfile {
  id: string;
  name: string;
  host: string;
  port: string;
}

export interface EntryDraft {
  company: string;
  link: string;
  category: Category;
}

export interface ApiResult<T = unknown> {
  ok: boolean;
  status: number;
  code: number;
  message: string | null;
  data: T | null;
}

export interface CredentialInfo {
  valid?: boolean;
  scope?: string;
  username?: string;
  displayName?: string;
  avatarUrl?: string | null;
  expiresOn?: string;
  reason?: string;
  message?: string;
  resources?: string[];
}

export interface QuickEntryDefaults {
  defaultCategory?: Category;
  serverTime?: string;
  items?: string[];
}

export interface OAuthTokenResult {
  token: string;
  tokenType: string;
  expiresIn?: number;
  expiresAt?: number;
  scope?: string;
  refreshToken?: string;
}

export interface OAuthCredential {
  token: string;
  serverUrl: string;
  refreshToken?: string;
  expiresAt?: number;
}

export interface StoredOAuthPending {
  requestId: string;
  state: string;
  verifier: string;
  redirectUri: string;
  serverUrl: string;
  clientId: string;
  createdAt: number;
}

export interface OAuthResultMessage {
  type: "jobtrack:oauth-result";
  requestId: string;
  ok: boolean;
  token?: string;
  tokenType?: string;
  expiresIn?: number;
  expiresAt?: number;
  scope?: string;
  refreshToken?: string;
  error?: string;
  code?: string;
}

export interface ExternalOAuthCallbackMessage {
  type: "resumetrail:oauth-callback";
  state: string;
  code?: string;
  error?: string;
  errorDescription?: string;
}
