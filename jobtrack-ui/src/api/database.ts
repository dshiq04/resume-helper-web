import { downloadBlob, request } from "../utils/request";
import type { DatabaseInfo, DatabaseTestResult } from "./types";

/** 对应后端 DatabaseController：数据库配置只读，来源于 application-{profile}.yml。 */
export const databaseApi = {
  info() {
    return request<DatabaseInfo>("/system/database");
  },
  test() {
    return request<DatabaseTestResult>("/system/database/test", { timeout: 30_000 });
  },
  /** 下载全库逻辑备份（.sql）。 */
  async backup() {
    const blob = await request<Blob>("/system/database/backup", {
      responseType: "blob",
      timeout: 180_000,
    });
    const stamp = new Date()
      .toISOString()
      .replace(/[-:T]/g, "")
      .slice(0, 14);
    downloadBlob(blob, `resume-trail-backup-${stamp}.sql`);
  },
  /** 上传并恢复 .sql 备份。 */
  restore(file: File) {
    const data = new FormData();
    data.append("file", file);
    return request<{ restored: boolean; statements: number }>("/system/database/restore", {
      method: "POST",
      data,
      timeout: 300_000,
    });
  },
};
