import { aigcRequest } from "../utils/aigc-request";

/** AIGC 服务健康检查响应（对应 GET /api/aigc/health）。 */
export interface AigcHealth {
  status: "ok";
  service: string;
  version: string;
  env: string;
  timestamp: string;
}

/** 对应 jobtrack-aigc 模块（路由前缀 /api/aigc）。 */
export const aigcApi = {
  health() {
    return aigcRequest<AigcHealth>("/health", {
      handleUnauthorized: false,
    });
  },
};
