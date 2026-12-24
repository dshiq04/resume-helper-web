import { REQUEST_ID_HEADER, request } from "../utils/request";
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
}

export interface ApplicationCollectionUpdateInput {
  name: string;
  startAt: string;
  endAt: string;
  isPublic: boolean;
  password?: string;
  allowComment: boolean;
  allowAnonymousComment: boolean;
}

/** 本人端投递集管理（需登录），对应后端 ApplicationCollectionController。 */
function requestIdHeaders(requestId?: string) {
  return requestId ? { [REQUEST_ID_HEADER]: requestId } : undefined;
}

export const collectionApi = {
  create(input: ApplicationCollectionCreateInput, requestId?: string) {
    return request<ApplicationCollection>("/application-collections", {
      method: "POST",
      data: input,
      headers: requestIdHeaders(requestId),
    });
  },
  list() {
    return request<ApplicationCollection[]>("/application-collections");
  },
  get(id: string) {
    return request<ApplicationCollection>(`/application-collections/${id}`);
  },
  update(id: string, input: ApplicationCollectionUpdateInput, requestId?: string) {
    return request<ApplicationCollection>(`/application-collections/${id}`, {
      method: "PUT",
      data: input,
      headers: requestIdHeaders(requestId),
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
  addItems(id: string, applicationIds: string[], requestId?: string) {
    return request<{ added: number }>(`/application-collections/${id}/items`, {
      method: "POST",
      data: { applicationIds },
      headers: requestIdHeaders(requestId),
    });
  },
  removeItem(id: string, itemId: string, requestId?: string) {
    return request<{ deleted: number }>(
      `/application-collections/${id}/items/${itemId}`,
      { method: "DELETE", headers: requestIdHeaders(requestId) },
    );
  },
};

/** 管理员代管指定用户的投递集时切换接口前缀（修改/删子项不受启用状态限制）。 */
export function collectionApiFor(adminUserId?: string) {
  if (!adminUserId) return collectionApi;
  const base = `/admin/users/${encodeURIComponent(adminUserId)}/application-collections`;
  return {
    create: collectionApi.create,
    list: collectionApi.list,
    get(id: string) {
      return request<ApplicationCollection>(`${base}/${id}`);
    },
    update(id: string, input: ApplicationCollectionUpdateInput, requestId?: string) {
      return request<ApplicationCollection>(`${base}/${id}`, {
        method: "PUT",
        data: input,
        headers: requestIdHeaders(requestId),
      });
    },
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
        `${base}/${id}/items?${search.toString()}`,
      );
    },
    addItems(id: string, applicationIds: string[], requestId?: string) {
      return request<{ added: number }>(`${base}/${id}/items`, {
        method: "POST",
        data: { applicationIds },
        headers: requestIdHeaders(requestId),
      });
    },
    removeItem(id: string, itemId: string, requestId?: string) {
      return request<{ deleted: number }>(`${base}/${id}/items/${itemId}`, {
        method: "DELETE",
        headers: requestIdHeaders(requestId),
      });
    },
  };
}
