import { request } from "../utils/request";
import type { DailyStats, EnhancedStats, FunnelStats, GoalInfo, Stats } from "./types";

export interface StatsQuery {
  year?: number | "all";
  from?: string;
  to?: string;
}

/** 对应后端 StatsController。 */
export const statsApi = {
  overview(query?: StatsQuery) {
    return request<Stats>("/stats", { params: normalize(query) });
  },
  daily(query?: StatsQuery) {
    return request<DailyStats>("/stats/daily", { params: normalize(query) });
  },
  funnel(query?: StatsQuery) {
    return request<FunnelStats>("/stats/funnel", { params: normalize(query) });
  },
  enhanced(query?: StatsQuery) {
    return request<EnhancedStats>("/stats/enhanced", { params: normalize(query) });
  },
  goal() {
    return request<GoalInfo>("/stats/goal");
  },
  /** 更新周投递目标，0 表示清除目标；返回最新打卡状态。 */
  updateGoal(weeklyGoal: number) {
    return request<GoalInfo>("/stats/goal", { method: "PUT", data: { weeklyGoal } });
  },
};

function normalize(query?: StatsQuery) {
  if (!query) return undefined;
  const params: Record<string, string | number> = {};
  if (query.year && query.year !== "all") params.year = query.year;
  if (query.from) params.from = query.from;
  if (query.to) params.to = query.to;
  return Object.keys(params).length > 0 ? params : undefined;
}
