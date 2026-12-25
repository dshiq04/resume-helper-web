export const DEFAULT_HOST = "http://127.0.0.1";
export const DEFAULT_PORT = "18080";
export const DEFAULT_SERVER = `${DEFAULT_HOST}:${DEFAULT_PORT}`;

export const SERVER_KEY = "jobtrack.serverUrl";
export const CODE_KEY = "jobtrack.accessCode";
export const SSO_TOKEN_KEY = "jobtrack.ssoToken";
export const SSO_REFRESH_TOKEN_KEY = "jobtrack.ssoRefreshToken";
export const SSO_EXPIRES_AT_KEY = "jobtrack.ssoExpiresAt";
/** 旧版多凭证数组存储键，仅用于清理迁移回单个 ssoToken。 */
export const LEGACY_SSO_TOKENS_KEY = "jobtrack.ssoTokens";
export const CATEGORY_KEY = "jobtrack.defaultCategory";
export const DRAFT_KEY = "jobtrack.entryDraft";
export const ENVS_KEY = "jobtrack.serverProfiles";
export const ACTIVE_ENV_KEY = "jobtrack.activeProfileId";
export const PENDING_KEY = "jobtrack.oauthPending";
export const LOCALE_KEY = "jobtrack.locale";

export const REQUEST_ID_HEADER = "X-Request-Id";

export const CLIENT_ID = "resumetrail-extension";
export const SCOPE = "dashboard applications resumes job_fairs shares statistics trash";
export const CALLBACK_PATH = "/api/oauth/browser-callback";
export const VALIDATE_PATH = "/api/oauth/validate";
