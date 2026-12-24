import { request } from "../utils/request";
import type { Application, DeleteResult, PageResult, TrashItem } from "./types";

/** 对应后端 TrashController。 */
export const trashApi = {
  list(params: { page: number; pageSize: number }) {
    return request<PageResult<TrashItem>>(
      `/trash?page=${params.page}&pageSize=${params.pageSize}`,
    );
  },
  restore(id: string) {
    return request<Application>(`/trash/${id}/restore`, { method: "POST" });
  },
  remove(id: string) {
    return request<DeleteResult>(`/trash/${id}`, { method: "DELETE" });
  },
  empty() {
    return request<DeleteResult>("/trash", { method: "DELETE" });
  },
};
