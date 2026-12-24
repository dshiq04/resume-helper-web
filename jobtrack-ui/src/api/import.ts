import { downloadBlob, request } from "../utils/request";
import type { Application, Category, ImportResult } from "./types";

export type ExportFormat = "xlsx" | "csv" | "json";

const FILE_NAMES: Record<ExportFormat, string> = {
  xlsx: "投递台账.xlsx",
  csv: "投递台账.csv",
  json: "投递台账.json",
};

/** 投递台账 Excel / CSV / JSON 导入与导出。 */
export const importApi = {
  async downloadTemplate() {
    const blob = await request<Blob>("/applications/template", { responseType: "blob" });
    downloadBlob(blob, "投递导入模板.xlsx");
  },
  /**
   * 按投递类型与投递时间范围导出投递台账。
   * 不传筛选条件时导出全部记录。
   */
  async exportApplications(
    params: { categories?: Category[]; from?: string; to?: string; format?: ExportFormat } = {},
  ) {
    const search = new URLSearchParams();
    params.categories?.forEach((category) => search.append("categories", category));
    if (params.from) search.set("from", params.from);
    if (params.to) search.set("to", params.to);
    const format = params.format ?? "xlsx";
    search.set("format", format);
    const blob = await request<Blob>(`/applications/export?${search.toString()}`, {
      responseType: "blob",
    });
    downloadBlob(blob, FILE_NAMES[format]);
  },
  /** 导出接口同筛选条件的原始记录，供前端 PDF 模板渲染。 */
  exportRecords(params: { categories?: Category[]; from?: string; to?: string } = {}) {
    const search = new URLSearchParams();
    params.categories?.forEach((category) => search.append("categories", category));
    if (params.from) search.set("from", params.from);
    if (params.to) search.set("to", params.to);
    return request<Application[]>(
      `/applications/export-data${search.toString() ? `?${search.toString()}` : ""}`,
    );
  },
  /** 按导入模板的列导出当前工作区的全部投递记录（注销账号前可用）。 */
  async exportAll() {
    await importApi.exportApplications();
  },
  importFile(file: File) {
    const data = new FormData();
    data.append("file", file);
    return request<ImportResult>("/applications/import", {
      method: "POST",
      data,
      timeout: 120_000,
    });
  },
};
