import { request } from "../utils/request";
import type { PageResult } from "./types";

export interface OAuthAppName {
  locale: string;
  name: string;
}

export interface OAuthClientApp {
  id: string;
  businessId: string;
  enabled: boolean;
  names: OAuthAppName[];
  redirectUris: string[];
  scopes: string[];
  sortOrder?: number;
  imageUrl?: string | null;
  imageOriginalName?: string | null;
  imageContentType?: string | null;
  imageSize?: number | null;
  createdBy?: string | null;
  updatedBy?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface OAuthClientAppInput {
  businessId: string;
  enabled: boolean;
  names: OAuthAppName[];
  redirectUris: string[];
  scopes: string[];
  sortOrder?: number;
}

/** 管理员 · 授权应用管理接口 /api/admin/oauth-apps。 */
export const oauthAppAdminApi = {
  list(params: { page?: number; pageSize?: number; search?: string; enabled?: boolean } = {}) {
    const query = new URLSearchParams();
    query.set("page", String(params.page ?? 1));
    query.set("pageSize", String(params.pageSize ?? 10));
    if (params.search) query.set("search", params.search);
    if (params.enabled !== undefined) query.set("enabled", String(params.enabled));
    return request<PageResult<OAuthClientApp>>(`/admin/oauth-apps?${query.toString()}`);
  },
  create(input: OAuthClientAppInput) {
    return request<OAuthClientApp>("/admin/oauth-apps", { method: "POST", data: input });
  },
  update(id: string, input: OAuthClientAppInput) {
    return request<OAuthClientApp>(`/admin/oauth-apps/${id}`, {
      method: "PUT",
      data: input,
    });
  },
  setEnabled(id: string, enabled: boolean) {
    return request<OAuthClientApp>(`/admin/oauth-apps/${id}/enabled`, {
      method: "PUT",
      data: { enabled },
    });
  },
  remove(id: string) {
    return request<{ deleted: boolean }>(`/admin/oauth-apps/${id}`, { method: "DELETE" });
  },
  uploadImage(id: string, file: File) {
    const data = new FormData();
    data.append("file", file);
    return request<OAuthClientApp>(`/admin/oauth-apps/${id}/image`, {
      method: "POST",
      data,
    });
  },
  deleteImage(id: string) {
    return request<OAuthClientApp>(`/admin/oauth-apps/${id}/image`, { method: "DELETE" });
  },
};
