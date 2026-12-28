import { request } from "../utils/request";
import type { Application, DeleteResult, PageResult, TrashItem } from "./types";

/** 按用户创建回收站接口：本人端 /trash，管理员代管 /admin/users/{id}/trash。 */
export function trashApiFor(adminUserId?: string) {
  const base = adminUserId
    ? `/admin/users/${encodeURIComponent(adminUserId)}/trash`
    : "/trash";
  return {
    list(params: { page: number; pageSize: number }) {
      return request<PageResult<TrashItem>>(
        `${base}?page=${params.page}&pageSize=${params.pageSize}`,
      );
    },
    restore(id: string) {
      return request<Application>(`${base}/${id}/restore`, { method: "POST" });
    },
    remove(id: string) {
      return request<DeleteResult>(`${base}/${id}`, { method: "DELETE" });
    },
    empty() {
      return request<DeleteResult>(base, { method: "DELETE" });
    },
  };
}

/** 对应后端 TrashController。 */
export const trashApi = trashApiFor();
