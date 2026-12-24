import { REQUEST_ID_HEADER, request } from "../utils/request";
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

function requestIdHeaders(requestId?: string) {
  return requestId ? { [REQUEST_ID_HEADER]: requestId } : undefined;
}

/** 待处理事项（待定 / 笔试 / 面试）的新增、修改与详情。 */
export const pendingEventApi = {
  create(input: PendingEventInput, requestId?: string) {
    return request<PendingEvent>("/applications/pending-events", {
      method: "POST",
      data: input,
      headers: requestIdHeaders(requestId),
    });
  },
  update(id: string, input: PendingEventInput, requestId?: string) {
    return request<PendingEvent>(`/applications/pending-events/${id}`, {
      method: "PUT",
      data: input,
      headers: requestIdHeaders(requestId),
    });
  },
  get(id: string) {
    return request<PendingEvent>(`/applications/pending-events/${id}`);
  },
  remove(id: string, requestId?: string) {
    return request<{ deleted: number }>(`/applications/pending-events/${id}`, {
      method: "DELETE",
      headers: requestIdHeaders(requestId),
    });
  },
};
