import { request } from "../utils/request";
import type {
  Application,
  ApplicationInput,
  ApplicationList,
  ApplicationSuggestList,
  ApplicationUpdate,
  Category,
  DeleteResult,
  DuplicateGroup,
  HistoryItem,
  HistoryResponse,
  ListParams,
  Status,
  YearList,
} from "./types";

/** 对应后端 ApplicationController。 */
export const applicationApi = {
  list(params: ListParams) {
    const query: Record<string, string | number> = {
      page: params.page ?? 1,
      pageSize: params.pageSize ?? 10,
    };
    if (params.search) query.search = params.search;
    if (params.category && params.category !== "all") query.category = params.category;
    if (params.status && params.status !== "all") query.status = params.status;
    if (params.channel) query.channel = params.channel;
    if (params.priority) query.priority = params.priority;
    if (params.year && params.year !== "all") query.year = params.year;
    if (params.from) query.from = params.from;
    if (params.to) query.to = params.to;
    return request<ApplicationList>("/applications", { params: query });
  },
  years(adminUserId?: string) {
    return request<YearList>(
      adminUserId
        ? `/admin/users/${encodeURIComponent(adminUserId)}/applications/years`
        : "/applications/years",
    );
  },
  create(input: ApplicationInput) {
    return request<Application>("/applications", { method: "POST", data: input });
  },
  get(id: string) {
    return request<Application>(`/application/${id}`);
  },
  update(id: string, input: ApplicationUpdate) {
    return request<Application>(`/application/${id}`, { method: "PUT", data: input });
  },
  remove(id: string) {
    return request<DeleteResult>(`/application/${id}`, { method: "DELETE" });
  },
  batchDelete(ids: string[]) {
    return request<DeleteResult>("/applications/batch-delete", {
      method: "POST",
      data: { ids },
    });
  },
  batchStatus(ids: string[], status: Status) {
    return request<{ updated: number }>("/applications/batch-status", {
      method: "PATCH",
      data: { ids, status },
    });
  },
  batchCategory(ids: string[], category: Category) {
    return request<{ updated: number }>("/applications/batch-category", {
      method: "PATCH",
      data: { ids, category },
    });
  },
  companies(search?: string) {
    return request<{ items: string[] }>("/applications/companies", {
      params: search ? { search } : undefined,
    });
  },
  /** 事项表单公司搜索联想：返回匹配的投递记录（按年度降序分页）。 */
  suggest(search?: string, page = 1, pageSize = 20) {
    const query: Record<string, string | number> = { page, pageSize };
    if (search) query.search = search;
    return request<ApplicationSuggestList>("/applications/suggest", { params: query });
  },
  history(id: string) {
    return request<HistoryResponse>(`/application/${id}/history`);
  },
  /** 同公司同岗位重复投递检测：返回出现次数大于 1 的分组。 */
  duplicates() {
    return request<DuplicateGroup[]>("/applications/duplicates");
  },
  appendHistory(id: string, status: Status, changedAt: string) {
    return request<{ items: HistoryItem[] }>(`/application/${id}/history`, {
      method: "POST",
      data: { status, changedAt },
    });
  },
  deleteHistory(id: string, changeId: string) {
    return request<HistoryResponse>(`/application/${id}/history/${changeId}`, {
      method: "DELETE",
    });
  },
};
