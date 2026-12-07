import { request } from "./client";
import type {
  ApplicationCollection,
  ApplicationCollectionItemPage,
} from "./types";

export interface ApplicationCollectionCreateInput {
  name: string;
  startAt: string;
  endAt: string;
  isPublic: boolean;
  /** 未公开投递集必填，最多 6 位，区分大小写。 */
  password?: string;
  allowComment: boolean;
  allowAnonymousComment: boolean;
  /** 至少选择 2 条投递。 */
  applicationIds: string[];
  /** 前端随机生成的 UUID，作为防重复提交的唯一请求标识。 */
  requestId: string;
}

export interface ApplicationCollectionUpdateInput {
  /** 本次修改新生成的 UUID，用于识别重复修改请求。 */
  requestId: string;
  name: string;
  startAt: string;
  endAt: string;
  isPublic: boolean;
  password?: string;
  allowComment: boolean;
  allowAnonymousComment: boolean;
}

/** 本人端投递集管理（需登录），对应后端 ApplicationCollectionController。 */
export const collectionApi = {
  create(input: ApplicationCollectionCreateInput) {
    return request<ApplicationCollection>("/application-collections", {
      method: "POST",
      data: input,
    });
  },
  list() {
    return request<ApplicationCollection[]>("/application-collections");
  },
  get(id: string) {
    return request<ApplicationCollection>(`/application-collections/${id}`);
  },
  update(id: string, input: ApplicationCollectionUpdateInput) {
    return request<ApplicationCollection>(`/application-collections/${id}`, {
      method: "PUT",
      data: input,
    });
  },
  /** 投递集子项分页：搜索、按投递类型筛选。 */
  items(
    id: string,
    params: { search?: string; category?: string; page?: number; pageSize?: number } = {},
  ) {
    const search = new URLSearchParams();
    if (params.search) search.set("search", params.search);
    if (params.category) search.set("category", params.category);
    search.set("page", String(params.page ?? 1));
    search.set("pageSize", String(params.pageSize ?? 10));
    return request<ApplicationCollectionItemPage>(
      `/application-collections/${id}/items?${search.toString()}`,
    );
  },
  addItems(id: string, applicationIds: string[]) {
    return request<{ added: number }>(`/application-collections/${id}/items`, {
      method: "POST",
      data: { applicationIds },
    });
  },
  removeItem(id: string, itemId: string) {
    return request<{ deleted: number }>(
      `/application-collections/${id}/items/${itemId}`,
      { method: "DELETE" },
    );
  },
};
