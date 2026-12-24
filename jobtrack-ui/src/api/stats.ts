import { request } from "../utils/request";
import type { DailyStats, EnhancedStats, FunnelStats, GoalInfo, Stats } from "./types";

export interface StatsQuery {
  year?: number | "all";
  from?: string;
  to?: string;
}

/** 按用户创建统计接口：本人端 /stats，管理员代管 /admin/users/{id}/stats。 */
export function statsApiFor(adminUserId?: string) {
  const base = adminUserId
    ? `/admin/users/${encodeURIComponent(adminUserId)}/stats`
    : "/stats";
  return {
    overview(query?: StatsQuery) {
      return request<Stats>(base, { params: normalize(query) });
    },
    daily(query?: StatsQuery) {
      return request<DailyStats>(`${base}/daily`, { params: normalize(query) });
    },
    funnel(query?: StatsQuery) {
      return request<FunnelStats>(`${base}/funnel`, { params: normalize(query) });
    },
    enhanced(query?: StatsQuery) {
      return request<EnhancedStats>(`${base}/enhanced`, { params: normalize(query) });
    },
    goal() {
      return request<GoalInfo>(`${base}/goal`);
    },
    /** 更新周投递目标，0 表示清除目标；返回最新打卡状态。 */
    updateGoal(weeklyGoal: number) {
      return request<GoalInfo>(`${base}/goal`, { method: "PUT", data: { weeklyGoal } });
    },
  };
}

/** 对应后端 StatsController。 */
export const statsApi = statsApiFor();

function normalize(query?: StatsQuery) {
  if (!query) return undefined;
  const params: Record<string, string | number> = {};
  if (query.year && query.year !== "all") params.year = query.year;
  if (query.from) params.from = query.from;
  if (query.to) params.to = query.to;
  return Object.keys(params).length > 0 ? params : undefined;
}
