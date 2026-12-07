import { request } from "./client";
import type {
  DashboardData,
  DashboardDayDetail,
  PendingEvent,
  PendingEventInput,
} from "./types";

/** 对应后端 DashboardController。 */
export const dashboardApi = {
  /** 仪表盘聚合数据；month 为 yyyy-MM，缺省为服务器当前月份。 */
  dashboard(month?: string) {
    return request<DashboardData>("/applications/dashboard", {
      params: month ? { month } : undefined,
    });
  },
  /** 日历单日详情。 */
  calendarDay(date: string) {
    return request<DashboardDayDetail>(`/applications/dashboard/calendar/${date}`);
  },
};

/** 待处理事项（待定 / 笔试 / 面试）的新增、修改与详情。 */
export const pendingEventApi = {
  create(input: PendingEventInput) {
    return request<PendingEvent>("/applications/pending-events", {
      method: "POST",
      data: input,
    });
  },
  update(id: string, input: Omit<PendingEventInput, "requestId">) {
    return request<PendingEvent>(`/applications/pending-events/${id}`, {
      method: "PUT",
      data: input,
    });
  },
  get(id: string) {
    return request<PendingEvent>(`/applications/pending-events/${id}`);
  },
  remove(id: string) {
    return request<{ deleted: number }>(`/applications/pending-events/${id}`, {
      method: "DELETE",
    });
  },
};
