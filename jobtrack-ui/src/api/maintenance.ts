import { request } from "../utils/request";
import type { MaintenancePublicRecord, MaintenancePublicStatus } from "./types";

/** 对应后端 MaintenancePublicController：登录页与服务状态页可读。 */
export const maintenanceApi = {
  status() {
    return request<MaintenancePublicStatus>("/maintenance", { handleUnauthorized: false });
  },
  /** 最近维护记录：默认 10 条，不包含操作人信息。 */
  records(limit = 10) {
    return request<MaintenancePublicRecord[]>(`/maintenance/records?limit=${limit}`, {
      handleUnauthorized: false,
    });
  },
};
