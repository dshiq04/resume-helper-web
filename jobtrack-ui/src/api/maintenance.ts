import { request } from "./client";
import type { MaintenancePublicStatus } from "./types";

/** 对应后端 MaintenancePublicController：登录页读取维护公告。 */
export const maintenanceApi = {
  status() {
    return request<MaintenancePublicStatus>("/maintenance", { handleUnauthorized: false });
  },
};
