import { lazy, Suspense } from "react";
import { Spin } from "antd";

// 招聘会页面依赖省市区级联数据（体积较大），与路由保持一致使用懒加载，
// 避免被主包静态引入后使路由的按需分包失效（INEFFECTIVE_DYNAMIC_IMPORT）。
const JobFairsPage = lazy(() =>
  import("../JobFairsPage").then((module) => ({ default: module.JobFairsPage })),
);

/** 管理员查看指定用户的招聘会：复用普通用户招聘会列表，接口切换到目标用户工作区。 */
export function AdminUserJobFairsPanel({ userId }: { userId: string }) {
  return (
    <Suspense
      fallback={
        <div style={{ display: "grid", placeItems: "center", minHeight: 240 }}>
          <Spin />
        </div>
      }
    >
      <JobFairsPage adminUserId={userId} />
    </Suspense>
  );
}
