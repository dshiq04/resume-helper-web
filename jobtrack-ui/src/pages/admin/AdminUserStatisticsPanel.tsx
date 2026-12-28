import { lazy, Suspense } from "react";
import { Spin } from "antd";

// 统计页依赖 echarts，按需懒加载，避免打进主包。
const StatisticsPage = lazy(() =>
  import("../StatisticsPage").then((module) => ({ default: module.StatisticsPage })),
);

/** 管理员查看指定用户的统计分析：复用统计页，接口切换到目标用户工作区。 */
export function AdminUserStatisticsPanel({ userId }: { userId: string }) {
  return (
    <section className="admin-detail-card admin-user-statistics">
      <Suspense
        fallback={
          <div style={{ display: "grid", placeItems: "center", minHeight: 240 }}>
            <Spin />
          </div>
        }
      >
        <StatisticsPage adminUserId={userId} />
      </Suspense>
    </section>
  );
}
