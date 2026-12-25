import { aigcRequest } from "../utils/aigc-request";

/** AIGC 服务健康检查响应（对应 GET /api/aigc/health）。 */
export interface AigcHealth {
  status: "ok";
  service: string;
  version: string;
  env: string;
  timestamp: string;
}

/** AIGC 当前 OAuth 2.1 登录用户（对应 GET /api/aigc/auth/me）。 */
export interface AigcUser {
  id: string;
  tenantId: string;
  username: string;
  displayName: string;
  role: string;
  status: string;
  tenantName: string;
  avatarUrl?: string | null;
  permissions?: string[];
}

/** 对应 jobtrack-aigc 模块（路由前缀 /api/aigc）。 */
export const aigcApi = {
  health() {
    return aigcRequest<AigcHealth>("/health", {
      handleUnauthorized: false,
    });
  },
  me() {
    return aigcRequest<AigcUser>("/auth/me");
  },
};
