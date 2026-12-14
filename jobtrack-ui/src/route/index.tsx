import { lazy, Suspense, type ReactNode } from "react";
import type { RouteObject } from "react-router-dom";
import { Navigate, useParams } from "react-router-dom";
import { Spin } from "antd";
import { useAuth } from "../context/AuthContext";
import { AppLayout } from "../layouts/AppLayout";
import { AccountCancelEntryPage } from "../pages/AccountCancelEntryPage";
import { AccountCancelPage } from "../pages/AccountCancelPage";
import { AccountPage } from "../pages/AccountPage";
import { AccountProfilePage } from "../pages/AccountProfilePage";
import { AccountTokensPage } from "../pages/AccountTokensPage";
import { AccountResumePage } from "../features/profile/AccountResumePage";
import {
  PublicProfileCollectionsTab,
  PublicProfileIndex,
  PublicProfileJobFairsTab,
  PublicProfileLayout,
  PublicProfileResumeTab,
  PublicProfileSharesTab,
} from "../features/profile/PublicProfilePage";
import { TwoFactorPage } from "../pages/TwoFactorPage";
import { ApplicationDetailPage } from "../pages/ApplicationDetailPage";
import { DashboardPage } from "../pages/DashboardPage";
import { JobFairSharedPage } from "../pages/JobFairSharedPage";
import { OverviewPage } from "../pages/OverviewPage";
import { ResumesPage } from "../pages/ResumesPage";
import { ShareManagePage } from "../pages/ShareManagePage";
import { SharedApplicationPage } from "../pages/SharedApplicationPage";
import { ServiceStatusPage } from "../pages/ServiceStatusPage";
import { SettingsPage } from "../pages/SettingsPage";
import { TrashPage } from "../pages/TrashPage";
import { AdminOnlinePage } from "../pages/admin/AdminOnlinePage";
import { AdminOperationsPage } from "../pages/admin/AdminOperationsPage";
import { AdminPage } from "../pages/admin/AdminPage";
import { AdminPermissionsPage } from "../pages/admin/AdminPermissionsPage";
import { AdminMaintenancePage } from "../pages/admin/AdminMaintenancePage";
import { AdminUserDetailPage } from "../pages/admin/AdminUserDetailPage";
import { AdminUsersPage } from "../pages/admin/AdminUsersPage";
import {
  canGrantPermissions,
  canManageMaintenance,
  canManageUsers,
  canViewOnline,
  canViewOperations,
  hasAdminPermission,
  isAdminUser,
} from "../utils/permissions";

// 统计页依赖 echarts（体积大且非首屏），路由级动态 import 单独分包。
const StatisticsPage = lazy(() =>
  import("../pages/StatisticsPage").then((module) => ({
    default: module.StatisticsPage,
  })),
);

// 招聘会页面依赖省市区级联数据（体积较大），同样按路由懒加载。
const JobFairsPage = lazy(() =>
  import("../pages/JobFairsPage").then((module) => ({
    default: module.JobFairsPage,
  })),
);

const JobFairDetailPage = lazy(() =>
  import("../pages/JobFairDetailPage").then((module) => ({
    default: module.JobFairDetailPage,
  })),
);

/** 路由懒加载期间的兜底占位。 */
function PageSuspense({ children }: { children: ReactNode }) {
  return (
    <Suspense
      fallback={
        <div style={{ display: "grid", placeItems: "center", minHeight: "60vh" }}>
          <Spin size="large" />
        </div>
      }
    >
      {children}
    </Suspense>
  );
}

/** 管理员路由守卫：按子功能权限决定是否渲染管理员页面。 */
function AdminRoute({ children, permission }: { children: ReactNode; permission?: string }) {
  const { user } = useAuth();
  const allowed = permission
    ? hasAdminPermission(user, permission)
    : isAdminUser(user);
  return allowed ? <>{children}</> : <Navigate to="/" replace />;
}

/** 进入 /admin 时跳到当前账号拥有的第一个管理子页面。 */
function AdminIndexRedirect() {
  const { user } = useAuth();
  if (canManageUsers(user)) return <Navigate to="users" replace />;
  if (canViewOnline(user)) return <Navigate to="online" replace />;
  if (canViewOperations(user)) return <Navigate to="operations" replace />;
  if (canGrantPermissions(user)) return <Navigate to="permissions" replace />;
  if (canManageMaintenance(user)) return <Navigate to="maintenance" replace />;
  return <Navigate to="/" replace />;
}

/**
 * 登录完成后的跳转：支持 ?next=/resume-detail/{uuid} 这类
 * 「未登录评论 → 去登录 → 回到分享页」的重定向链路。
 */
function LoginRedirect() {
  const { user } = useAuth();
  const next = new URLSearchParams(window.location.search).get("next");
  if (user && next && next.startsWith("/") && !next.startsWith("//")) {
    return <Navigate to={next} replace />;
  }
  return <Navigate to="/" replace />;
}

/** 管理员查看指定用户的投递详情，详情接口会切换到目标用户的工作区。 */
function AdminApplicationDetailRoute() {
  const params = useParams();
  const userId = params.userId && /^[0-9]{1,50}$/.test(params.userId) ? params.userId : null;
  if (!userId) {
    return <Navigate to="/admin/users" replace />;
  }
  return <ApplicationDetailPage adminUserId={userId} />;
}

/** 管理员查看指定用户的招聘会详情，详情接口会切换到目标用户的工作区。 */
function AdminJobFairDetailRoute() {
  const params = useParams();
  const userId = params.userId && /^[0-9]{1,50}$/.test(params.userId) ? params.userId : null;
  if (!userId) {
    return <Navigate to="/admin/users" replace />;
  }
  return (
    <PageSuspense>
      <JobFairDetailPage adminUserId={userId} />
    </PageSuspense>
  );
}

/**
 * 应用路由表。
 *
 * <p>这里只维护路由属性（路径、页面元素、子路由与权限守卫），
 * 具体渲染交给 App.tsx 的 useRoutes。</p>
 */
export const appRoutes: RouteObject[] = [
  // 已登录时访问登录/注册页，回到工作台（或 next 参数指向的页面）。
  { path: "/login", element: <LoginRedirect /> },
  { path: "/register", element: <LoginRedirect /> },
  // 申请注销是独立整页，不套控制台外壳。
  { path: "/account/cancel/flow", element: <AccountCancelPage /> },
  // 分享页是公开只读页面：访客无需登录即可查看，不套控制台外壳。
  { path: "resume-detail/:uuid", element: <SharedApplicationPage /> },
  // 招聘会公开页同样无需登录，只读查看招聘会、意向企业与评论。
  { path: "job-fair-share/:uuid", element: <JobFairSharedPage /> },
  // 服务状态页公开可读：展示当前维护状态与最近维护记录。
  { path: "service-status", element: <ServiceStatusPage /> },
  // 公开个人主页：题头 + 横向路由菜单（简历 / 投递集 / 投递链接 / 招聘会）。
  {
    path: "u/:userId",
    element: <PublicProfileLayout />,
    children: [
      { index: true, element: <PublicProfileIndex /> },
      { path: "resume", element: <PublicProfileResumeTab /> },
      { path: "collections", element: <PublicProfileCollectionsTab /> },
      { path: "shares", element: <PublicProfileSharesTab /> },
      { path: "job-fairs", element: <PublicProfileJobFairsTab /> },
    ],
  },
  {
    element: <AppLayout />,
    children: [
      // 进入页面默认打开仪表盘。
      { index: true, element: <Navigate to="/dashboard" replace /> },
      { path: "dashboard", element: <OverviewPage /> },
      { path: "all", element: <DashboardPage category="all" /> },
      { path: "spring", element: <DashboardPage category="spring" /> },
      { path: "autumn", element: <DashboardPage category="autumn" /> },
      { path: "internship", element: <DashboardPage category="internship" /> },
      { path: "social", element: <DashboardPage category="social" /> },
      { path: "resumes", element: <ResumesPage /> },
      { path: "job-fairs", element: <PageSuspense><JobFairsPage /></PageSuspense> },
      { path: "job-fairs/:id", element: <PageSuspense><JobFairDetailPage /></PageSuspense> },
      { path: "shares", element: <ShareManagePage /> },
      { path: "statistics", element: <PageSuspense><StatisticsPage /></PageSuspense> },
      { path: "trash", element: <TrashPage /> },
      { path: "settings", element: <SettingsPage /> },
      {
        path: "account",
        element: <AccountPage />,
        children: [
          { index: true, element: <Navigate to="profile" replace /> },
          { path: "profile", element: <AccountProfilePage /> },
          { path: "resume", element: <AccountResumePage /> },
          { path: "two-factor", element: <TwoFactorPage /> },
          { path: "tokens", element: <AccountTokensPage /> },
          { path: "cancel", element: <AccountCancelEntryPage /> },
        ],
      },
      {
        path: "admin",
        element: (
          <AdminRoute>
            <AdminPage />
          </AdminRoute>
        ),
        children: [
          { index: true, element: <AdminIndexRedirect /> },
          {
            path: "users",
            element: (
              <AdminRoute permission="ADMIN_USERS">
                <AdminUsersPage />
              </AdminRoute>
            ),
          },
          {
            path: "users/:id",
            element: (
              <AdminRoute permission="ADMIN_USERS">
                <AdminUserDetailPage />
              </AdminRoute>
            ),
          },
          {
            path: "users/:userId/applications/:id",
            element: (
              <AdminRoute permission="ADMIN_USERS">
                <AdminApplicationDetailRoute />
              </AdminRoute>
            ),
          },
          {
            path: "users/:userId/job-fairs/:id",
            element: (
              <AdminRoute permission="ADMIN_USERS">
                <AdminJobFairDetailRoute />
              </AdminRoute>
            ),
          },
          {
            path: "online",
            element: (
              <AdminRoute permission="ADMIN_ONLINE">
                <AdminOnlinePage />
              </AdminRoute>
            ),
          },
          {
            path: "operations",
            element: (
              <AdminRoute permission="ADMIN_OPERATIONS">
                <AdminOperationsPage />
              </AdminRoute>
            ),
          },
          {
            path: "permissions",
            element: (
              <AdminRoute permission="ADMIN_PERMISSIONS">
                <AdminPermissionsPage />
              </AdminRoute>
            ),
          },
          {
            path: "maintenance",
            element: (
              <AdminRoute permission="ADMIN_MAINTENANCE">
                <AdminMaintenancePage />
              </AdminRoute>
            ),
          },
        ],
      },
      // 直接访问 /applications 时跳转到主列表，避免落到仪表盘造成困惑。
      { path: "applications", element: <Navigate to="/all" replace /> },
      { path: "applications/:id", element: <ApplicationDetailPage /> },
      { path: "*", element: <Navigate to="/" replace /> },
    ],
  },
];

export default appRoutes;
